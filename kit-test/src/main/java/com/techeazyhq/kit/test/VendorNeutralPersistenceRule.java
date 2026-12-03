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


package com.techeazyhq.kit.test;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * "The product is free of any one database vendor." A service's domain, use cases and interfaces reach data through ports
 * only; the code that speaks to a database (its driver, its SQL client, its migrations, a vendor-bound kit adapter) lives in
 * an adapter package named for the vendor, {@code <base>.infra.<vendor>}, such as {@code infra.postgres} or {@code infra.mongo}.
 * Moving to another vendor, or offering a second one, is then a new adapter package next to the first, proven by the same
 * contract tests, and no change to the core.
 *
 * <ul>
 *   <li>A class that depends on a database API must be in {@code <base>.infra.<vendor>..}, or be the composition root (a class
 *       directly in {@code <base>}, which wires the adapters).</li>
 *   <li>One vendor's adapter does not depend on another vendor's adapter, nor on another kind of database's API (a document
 *       store's in a relational adapter, or the reverse): each can be removed or replaced alone. Code that spans two stores,
 *       such as a reconciliation, compares what each adapter gives through a port.</li>
 * </ul>
 */
public final class VendorNeutralPersistenceRule {

    /** The vendors an adapter package may be named for. */
    public static final Set<String> VENDORS = Set.of("postgres", "mysql", "mariadb", "oracle", "sqlserver", "db2", "h2", "mongo",
            "cassandra", "dynamodb", "cosmos");

    /** Packages whose use binds code to a database, or to a vendor through a kit adapter. */
    static final List<String> DATABASE_APIS = List.of("java.sql.", "javax.sql.", "io.r2dbc.", "org.springframework.r2dbc.",
            "org.springframework.data.r2dbc.", "org.springframework.jdbc.", "org.springframework.data.jdbc.", "org.springframework.data.jpa.",
            "jakarta.persistence.", "org.hibernate.", "org.jooq.", "org.flywaydb.", "liquibase.", "org.postgresql.", "com.mysql.",
            "org.mariadb.", "oracle.jdbc.", "com.microsoft.sqlserver.", "com.ibm.db2.", "org.h2.", "com.mongodb.", "org.bson.",
            "org.springframework.data.mongodb.", "com.datastax.", "software.amazon.awssdk.services.dynamodb.", "com.azure.cosmos.",
            "com.techeazyhq.kit.cqrs.r2dbc.", "com.techeazyhq.kit.saga.r2dbc.", "com.techeazyhq.kit.mongo.");

    /** APIs of a document store: wrong in a relational adapter. */
    static final List<String> DOCUMENT_APIS = List.of("com.mongodb.", "org.bson.", "org.springframework.data.mongodb.",
            "com.techeazyhq.kit.mongo.", "com.datastax.", "software.amazon.awssdk.services.dynamodb.", "com.azure.cosmos.");

    /** APIs of a relational database: wrong in a document-store adapter. */
    static final List<String> RELATIONAL_APIS = List.of("java.sql.", "javax.sql.", "io.r2dbc.", "org.springframework.r2dbc.",
            "org.springframework.data.r2dbc.", "org.springframework.jdbc.", "org.springframework.data.jdbc.", "org.flywaydb.",
            "liquibase.", "com.techeazyhq.kit.cqrs.r2dbc.", "com.techeazyhq.kit.saga.r2dbc.");

    private static final Set<String> DOCUMENT_VENDORS = Set.of("mongo", "cassandra", "dynamodb", "cosmos");

    private VendorNeutralPersistenceRule() {
    }

    /** The violations, one line each, naming the class and what it reaches. */
    public static List<String> violations(JavaClasses classes, String basePackage) {
        List<String> found = new ArrayList<>();
        for (JavaClass user : classes) {
            String pkg = user.getPackageName();
            if (!pkg.equals(basePackage) && !pkg.startsWith(basePackage + ".")) {
                continue;
            }
            String vendor = vendorOf(pkg, basePackage);
            Set<String> apis = new TreeSet<>();
            Set<String> otherVendors = new TreeSet<>();
            for (Dependency d : user.getDirectDependenciesFromSelf()) {
                JavaClass target = d.getTargetClass();
                String name = target.getName();
                DATABASE_APIS.stream().filter(name::startsWith).findFirst().ifPresent(api -> apis.add(api.substring(0, api.length() - 1)));
                if (vendor != null) {
                    List<String> foreign = DOCUMENT_VENDORS.contains(vendor) ? RELATIONAL_APIS : DOCUMENT_APIS;
                    foreign.stream().filter(name::startsWith).findFirst()
                            .ifPresent(api -> otherVendors.add("another kind of database (" + api.substring(0, api.length() - 1) + ")"));
                }
                String targetVendor = vendorOf(target.getPackageName(), basePackage);
                if (vendor != null && targetVendor != null && !targetVendor.equals(vendor)) {
                    otherVendors.add(targetVendor);
                }
            }
            boolean compositionRoot = pkg.equals(basePackage);
            if (!apis.isEmpty() && vendor == null && !compositionRoot) {
                found.add(user.getName() + " uses " + String.join(", ", apis) + " outside a vendor adapter: move it to "
                        + basePackage + ".infra.<vendor> and reach it through a port");
            }
            if (!otherVendors.isEmpty()) {
                found.add(user.getName() + " (the " + vendor + " adapter) depends on " + String.join(", ", otherVendors)
                        + ": one adapter speaks to one database; compose them through ports instead");
            }
        }
        return found;
    }

    /** The vendor of an adapter package {@code <base>.infra.<vendor>[.…]}, or null. */
    static String vendorOf(String pkg, String basePackage) {
        String prefix = basePackage + ".infra.";
        if (!pkg.startsWith(prefix)) {
            return null;
        }
        String rest = pkg.substring(prefix.length());
        String first = rest.contains(".") ? rest.substring(0, rest.indexOf('.')) : rest;
        return VENDORS.contains(first) ? first : null;
    }
}
