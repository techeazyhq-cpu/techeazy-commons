/*
 * Copyright 2026 Vasantha Kumar
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

package com.techeazyhq.kit.mongo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mongodb.client.model.Filters;
import com.mongodb.reactivestreams.client.MongoClient;
import com.mongodb.reactivestreams.client.MongoClients;
import com.mongodb.reactivestreams.client.MongoDatabase;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The cross-tenant suite (STD-DB-04, the release gate), run against both layouts a product can choose per tenant: a collection shared
 * by many tenants, and a database per tenant ({@link TenantDatabases}). Each test does what the tenant-isolation page asks of every
 * layer: tenant A writes; tenant B then reads, lists, counts, changes, overwrites, deletes, erases and scans, with A's ids and with
 * filters that try to widen the search; every attempt finds nothing or changes nothing, the same answer as "does not exist", and
 * A's document is untouched afterwards.
 */
class TenantIsolationSuiteTest {

    private static final MongoDBContainer MONGO = new MongoDBContainer(DockerImageName.parse("mongo:7.0"));
    private static MongoClient client;

    @BeforeAll
    static void start() {
        MONGO.start();
        client = MongoClients.create(MONGO.getConnectionString());
    }

    @AfterAll
    static void stop() {
        client.close();
        MONGO.stop();
    }

    /** How the documents of tenants are laid out. Each call gives fresh tenants and fresh databases, so tests do not share data. */
    enum Layout {
        SHARED_COLLECTION {
            @Override
            Function<UUID, TenantDocuments> open(MongoClient client) {
                MongoDatabase database = client.getDatabase("shared_" + UUID.randomUUID().toString().replace("-", ""));
                ensure(database);
                TenantDocuments shared = new TenantDocuments(database.getCollection(COLLECTION));
                return tenant -> shared;
            }
        },
        DATABASE_PER_TENANT {
            @Override
            Function<UUID, TenantDocuments> open(MongoClient client) {
                TenantDatabases databases = new TenantDatabases(client, "kit_t");
                return tenant -> {
                    ensure(databases.of(tenant));
                    return databases.documents(tenant, COLLECTION);
                };
            }
        };

        static final String COLLECTION = "items";

        abstract Function<UUID, TenantDocuments> open(MongoClient client);

        static void ensure(MongoDatabase database) {
            MongoSchema.ensure(database, COLLECTION, Map.of("name", "string"), List.of("name")).block();
        }
    }

    /** One test's world: two tenants, A holding a document "shared-id", and B's own document under the same id. */
    private record World(UUID a, UUID b, TenantDocuments asA, TenantDocuments asB) {

        static World of(Layout layout) {
            Function<UUID, TenantDocuments> docs = layout.open(client);
            UUID a = UUID.randomUUID();
            UUID b = UUID.randomUUID();
            World world = new World(a, b, docs.apply(a), docs.apply(b));
            world.asA.insert(a, "a-only", Map.of("name", "A's secret")).block();
            world.asA.insert(a, "shared-id", Map.of("name", "A's record")).block();
            world.asB.insert(b, "shared-id", Map.of("name", "B's record")).block();
            return world;
        }

        void aIsUntouched() {
            assertEquals("A's secret", asA.findById(a, "a-only").block().getString("name"));
            assertEquals("A's record", asA.findById(a, "shared-id").block().getString("name"));
            assertEquals(2L, asA.count(a, null).block());
        }
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void tenantBCannotReadAnyOfTenantAsDocuments(Layout layout) {
        World w = World.of(layout);

        assertNull(w.asB.findById(w.b, "a-only").block(), "A's id read as B finds nothing");
        assertEquals("B's record", w.asB.findById(w.b, "shared-id").block().getString("name"), "the same id is B's own document");
        assertEquals(Set.of("shared-id"), ids(w.asB.find(w.b, null, null, 1000)));
        assertEquals(Set.of("shared-id"), ids(w.asB.findAll(w.b)), "maintenance of B sees B only");
        assertEquals(1L, w.asB.count(w.b, null).block());
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void aFilterCannotWidenTenantBsSearchToTenantA(Layout layout) {
        World w = World.of(layout);
        String a = w.a.toString();

        for (Bson filter : List.of(Filters.eq("tenantId", a), Filters.ne("tenantId", w.b.toString()),
                Filters.or(Filters.eq("tenantId", a), Filters.exists("name")), Filters.in("id", "a-only", "shared-id"),
                new Document("$or", List.of(new Document("tenantId", a), new Document())), Filters.regex("name", "^A"))) {
            Set<String> found = ids(w.asB.find(w.b, filter, null, 1000));
            assertFalse(found.contains("a-only"), filter.toString());
            for (String name : names(w.asB.find(w.b, filter, null, 1000))) {
                assertFalse(name.startsWith("A's"), filter + " reached " + name);
            }
            assertTrue(w.asB.count(w.b, filter).block() <= 1L, filter.toString());
        }
        w.aIsUntouched();
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void tenantBCannotChangeOrDeleteTenantAsDocumentsEvenWithTheirIds(Layout layout) {
        World w = World.of(layout);

        assertFalse(w.asB.replace(w.b, "a-only", Map.of("name", "overwritten by B")).block(), "replace finds nothing");
        assertFalse(w.asB.delete(w.b, "a-only").block(), "delete finds nothing");
        assertTrue(w.asB.replace(w.b, "shared-id", Map.of("name", "B changed its own")).block());
        assertTrue(w.asB.delete(w.b, "shared-id").block(), "B deletes its own document of the same id");

        w.aIsUntouched();
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void aNewerVersionFromTenantBNeverOverwritesTenantAsReadModel(Layout layout) {
        World w = World.of(layout);
        assertTrue(w.asA.upsertIfNewer(w.a, "view-1", 5, Map.of("name", "A's view")).block());

        // B projecting an event for the same id with a much newer version writes B's own view, never A's
        assertTrue(w.asB.upsertIfNewer(w.b, "view-1", 99, Map.of("name", "B's view")).block());
        assertTrue(w.asB.upsertIfNewer(w.b, "a-only", 99, Map.of("name", "B's view of a-only")).block());

        assertEquals("A's view", w.asA.findById(w.a, "view-1").block().getString("name"));
        assertEquals(5L, w.asA.findById(w.a, "view-1").block().getLong("v"));
        assertEquals("A's secret", w.asA.findById(w.a, "a-only").block().getString("name"));
        assertEquals("B's view", w.asB.findById(w.b, "view-1").block().getString("name"));
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void erasingTenantBLeavesEveryDocumentOfTenantA(Layout layout) {
        World w = World.of(layout);

        assertEquals(1L, w.asB.deleteAllOf(w.b).block(), "B's erasure removes B's one document");
        assertEquals(0L, w.asB.count(w.b, null).block());
        w.aIsUntouched();
    }

    @ParameterizedTest
    @EnumSource(Layout.class)
    void aDocumentOfOneTenantIsNeverReturnedForTheOtherUnderLoad(Layout layout) {
        World w = World.of(layout);
        Flux.range(0, 200).flatMap(i -> i % 2 == 0
                ? w.asA.insert(w.a, "n-" + i, Map.of("name", "A's " + i))
                : w.asB.insert(w.b, "n-" + i, Map.of("name", "B's " + i)), 16).blockLast();

        for (String name : names(w.asB.findAll(w.b))) {
            assertTrue(name.startsWith("B's"), name);
        }
        for (String name : names(w.asA.findAll(w.a))) {
            assertTrue(name.startsWith("A's"), name);
        }
        assertEquals(101L, w.asB.count(w.b, null).block());
        assertEquals(102L, w.asA.count(w.a, null).block());
    }

    // ---- what only a database per tenant adds --------------------------------------------------------------------------------------

    @Test
    void aTenantsDatabaseRefusesEveryCallThatNamesAnotherTenant() {
        TenantDatabases databases = new TenantDatabases(client, "kit_t");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Layout.ensure(databases.of(a));
        TenantDocuments asA = databases.documents(a, Layout.COLLECTION);
        asA.insert(a, "x", Map.of("name", "A's")).block();

        List<Runnable> callsNamingB = List.of(
                () -> asA.insert(b, "y", Map.of("name", "B's in A's database")).block(),
                () -> asA.findById(b, "x").block(),
                () -> asA.find(b, null, null, 10).blockLast(),
                () -> asA.find(b, Filters.exists("name"), null, 10).blockLast(),
                () -> asA.findAll(b).blockLast(),
                () -> asA.count(b, null).block(),
                () -> asA.upsertIfNewer(b, "x", 9, Map.of("name", "B's")).block(),
                () -> asA.replace(b, "x", Map.of("name", "B's")).block(),
                () -> asA.delete(b, "x").block(),
                () -> asA.deleteAllOf(b).block());
        for (Runnable call : callsNamingB) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, call::run);
            assertFalse(e.getMessage().contains(a.toString()) || e.getMessage().contains(b.toString()), "the message names no tenant");
        }
        assertEquals(Set.of(a.toString()), new HashSet<>(asA.tenants().collectList().block()), "A's database holds A only");
        assertEquals("A's", asA.findById(a, "x").block().getString("name"));
    }

    @Test
    void tenantAsDocumentsAreNotInTenantBsDatabaseAtAllEvenReadRaw() {
        TenantDatabases databases = new TenantDatabases(client, "kit_t");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Layout.ensure(databases.of(a));
        Layout.ensure(databases.of(b));
        databases.documents(a, Layout.COLLECTION).insert(a, "x", Map.of("name", "A's")).block();

        // below the library, as a support tool connected to B's database would see it
        long inB = Mono.from(databases.of(b).getCollection(Layout.COLLECTION).countDocuments()).block();
        assertEquals(0L, inB);
        assertFalse(databases.of(a).getName().equals(databases.of(b).getName()));
        assertTrue(databases.of(a).getName().matches("kit_t_[0-9a-f]{32}"), "the name is the prefix and the tenant id, nothing else");
    }

    @Test
    void droppingOneTenantsDatabaseLeavesTheOtherTenantsDatabase() {
        TenantDatabases databases = new TenantDatabases(client, "kit_t");
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Layout.ensure(databases.of(a));
        Layout.ensure(databases.of(b));
        databases.documents(a, Layout.COLLECTION).insert(a, "x", Map.of("name", "A's")).block();
        databases.documents(b, Layout.COLLECTION).insert(b, "x", Map.of("name", "B's")).block();

        Mono.from(databases.of(b).drop()).block();

        assertEquals("A's", databases.documents(a, Layout.COLLECTION).findById(a, "x").block().getString("name"));
        assertNull(databases.documents(b, Layout.COLLECTION).findById(b, "x").block());
    }

    @Test
    void theValidatorInATenantsDatabaseStillRefusesADocumentWithNoTenant() {
        TenantDatabases databases = new TenantDatabases(client, "kit_t");
        UUID a = UUID.randomUUID();
        Layout.ensure(databases.of(a));

        assertThrows(com.mongodb.MongoWriteException.class, () -> Mono.from(databases.of(a).getCollection(Layout.COLLECTION)
                .insertOne(new Document("id", "x").append("name", "n").append("v", 0L))).block());
    }

    private static Set<String> ids(Flux<Document> documents) {
        return new HashSet<>(documents.map(d -> d.getString("id")).collectList().block());
    }

    private static List<String> names(Flux<Document> documents) {
        return documents.map(d -> d.getString("name")).collectList().block();
    }
}
