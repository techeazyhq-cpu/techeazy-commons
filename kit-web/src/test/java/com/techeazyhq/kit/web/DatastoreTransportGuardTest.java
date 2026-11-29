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

package com.techeazyhq.kit.web;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A plaintext datastore connection, or one that does not check who answers, is refused; the message never holds the URL. */
class DatastoreTransportGuardTest {

    private static String refusal(Runnable call) {
        return assertThrows(IllegalStateException.class, call::run).getMessage();
    }

    @Test
    void postgresNeedsVerifyFull() {
        assertDoesNotThrow(() -> DatastoreTransportGuard.postgresR2dbc("r2dbc.url", "r2dbc:postgresql://db.internal:5432/ogh?schema=ref&sslMode=verify-full", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.postgresR2dbc("r2dbc.url", "r2dbc:postgresql://db/ogh?sslmode=VERIFY_FULL", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.postgresJdbc("flyway.url", "jdbc:postgresql://db/ogh?sslmode=verify-full", false));
        for (String bad : new String[] {"r2dbc:postgresql://db/ogh", "r2dbc:postgresql://db/ogh?sslMode=disable", "r2dbc:postgresql://db/ogh?ssl=true",
                "r2dbc:postgresql://db/ogh?sslMode=require", "r2dbc:postgresql://db/ogh?sslMode=verify-ca"}) {
            assertTrue(refusal(() -> DatastoreTransportGuard.postgresR2dbc("r2dbc.url", bad, false)).contains("r2dbc.url"), bad);
        }
        for (String bad : new String[] {"jdbc:postgresql://db/ogh", "jdbc:postgresql://db/ogh?sslmode=require", "jdbc:postgresql://db/ogh?sslmode=prefer",
                "jdbc:postgresql://db/ogh?sslmode=verify-full&sslfactory=org.postgresql.ssl.NonValidatingFactory"}) {
            assertTrue(refusal(() -> DatastoreTransportGuard.postgresJdbc("flyway.url", bad, false)).contains("flyway.url"), bad);
        }
    }

    @Test
    void anotherKindOfUrlIsNotMistakenForPostgres() {
        assertTrue(refusal(() -> DatastoreTransportGuard.postgresR2dbc("s", "mysql://db/x?sslmode=verify-full", false)).contains("not a PostgreSQL"));
    }

    @Test
    void mongoNeedsTlsAndACheckedCertificate() {
        assertDoesNotThrow(() -> DatastoreTransportGuard.mongo("m", "mongodb+srv://u:p@cluster.internal/ogh", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.mongo("m", "mongodb://h1,h2/ogh?replicaSet=rs0&tls=true", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.mongo("m", "mongodb://h1/ogh?ssl=true", false));
        for (String bad : new String[] {"mongodb://h1/ogh", "mongodb://h1/ogh?tls=false", "mongodb+srv://h1/ogh?tls=false",
                "mongodb://h1/ogh?tls=true&tlsAllowInvalidCertificates=true", "mongodb://h1/ogh?tls=true&tlsInsecure=true",
                // transport:allow-cleartext this URL is the input of the test that the guard refuses it
                "mongodb://h1/ogh?tls=true&tlsAllowInvalidHostnames=true", "http://h1/ogh"}) {
            refusal(() -> DatastoreTransportGuard.mongo("m", bad, false));
        }
    }

    @Test
    void redisPulsarAndHttpsPeersNeedTheirTlsScheme() {
        assertDoesNotThrow(() -> DatastoreTransportGuard.redis("r", "rediss://cache:6380", false));
        refusal(() -> DatastoreTransportGuard.redis("r", "redis://cache:6379", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.pulsar("p", "pulsar+ssl://broker:6651", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.pulsar("p", "https://broker:8443", false));
        refusal(() -> DatastoreTransportGuard.pulsar("p", "pulsar://broker:6650", false));
        // transport:allow-cleartext this URL is the input of the test that the guard refuses it
        refusal(() -> DatastoreTransportGuard.pulsar("p", "http://broker:8080", false));
        refusal(() -> DatastoreTransportGuard.pulsar("p", "pulsar+ssl://broker:6651?allowInsecureConnection=true", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.https("idp", "https://idp.example/realms/x", false));
        // transport:allow-cleartext these URLs are the input of the test that the guard refuses them
        refusal(() -> DatastoreTransportGuard.https("idp", "http://idp.example/realms/x", false));
        refusal(() -> DatastoreTransportGuard.https("store", "s3://bucket", false));
    }

    @Test
    void aDevelopmentRunAndAnUnsetSettingAreAllowed() {
        assertDoesNotThrow(() -> DatastoreTransportGuard.postgresR2dbc("s", "r2dbc:postgresql://localhost/ogh", true));
        assertDoesNotThrow(() -> DatastoreTransportGuard.mongo("s", "mongodb://localhost", true));
        assertDoesNotThrow(() -> DatastoreTransportGuard.mongo("s", "", false));
        assertDoesNotThrow(() -> DatastoreTransportGuard.redis("s", null, false));
    }

    @Test
    void aRefusalNeverHoldsTheUrlOrItsPassword() {
        String message = refusal(() -> DatastoreTransportGuard.mongo("ogh.read-model.mongo-uri", "mongodb://admin:s3cr3t-pw@h1/ogh", false));
        assertFalse(message.contains("s3cr3t-pw") || message.contains("admin") || message.contains("h1/ogh"), message);
        assertTrue(message.contains("ogh.read-model.mongo-uri"));
    }
}
