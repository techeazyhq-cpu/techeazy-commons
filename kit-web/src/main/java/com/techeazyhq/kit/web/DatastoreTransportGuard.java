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

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Refuses a connection setting that would reach a datastore or a peer in cleartext, or that encrypts without checking who is on the
 * other end (the transport standard: TLS to PostgreSQL with {@code verify-full}, MongoDB, Redis, Pulsar, Keycloak and object storage).
 * Called at start-up with the configured URLs, so a service with a plaintext datastore connection does not start. A development run
 * ({@code development = true}: a developer's machine, a test) is allowed plaintext; it is never the default. An unset setting is
 * not checked: a service that does not use that store has nothing to refuse.
 *
 * <p>A message names the setting and the rule, never the URL: a connection string may carry a password.
 */
public final class DatastoreTransportGuard {

    private DatastoreTransportGuard() {
    }

    /** {@code r2dbc:postgresql://host/db?sslMode=verify-full}: encrypted, the certificate chain and the host name verified. */
    public static void postgresR2dbc(String setting, String url, boolean development) {
        if (skip(url, development)) {
            return;
        }
        if (!url.regionMatches(true, 0, "r2dbc:postgresql:", 0, 17) && !url.regionMatches(true, 0, "r2dbcs:postgresql:", 0, 18)) {
            throw refuse(setting, "is not a PostgreSQL R2DBC URL");
        }
        Map<String, String> query = query(url);
        verifyFull(setting, query.get("sslmode"));
        if (query.containsKey("sslhostnameverifier") || query.containsKey("sslfactory")) {
            throw refuse(setting, "replaces the certificate check with a custom one");
        }
    }

    /** {@code jdbc:postgresql://host/db?sslmode=verify-full}. */
    public static void postgresJdbc(String setting, String url, boolean development) {
        if (skip(url, development)) {
            return;
        }
        if (!url.regionMatches(true, 0, "jdbc:postgresql:", 0, 16)) {
            throw refuse(setting, "is not a PostgreSQL JDBC URL");
        }
        Map<String, String> query = query(url);
        verifyFull(setting, query.get("sslmode"));
        if (query.containsKey("sslfactory") || query.containsKey("sslhostnameverifier")) {
            throw refuse(setting, "replaces the certificate check with a custom one (a non-validating factory)");
        }
    }

    /** {@code mongodb+srv://...} or {@code mongodb://...?tls=true}, with no option that accepts any certificate. */
    public static void mongo(String setting, String uri, boolean development) {
        if (skip(uri, development)) {
            return;
        }
        String lower = uri.toLowerCase(Locale.ROOT);
        boolean srv = lower.startsWith("mongodb+srv://");
        if (!srv && !lower.startsWith("mongodb://")) {
            throw refuse(setting, "is not a MongoDB connection string");
        }
        Map<String, String> query = query(uri);
        String tls = query.containsKey("tls") ? query.get("tls") : query.get("ssl");
        if (tls == null ? !srv : !tls.equalsIgnoreCase("true")) {
            throw refuse(setting, "does not use TLS (tls=true, or a mongodb+srv:// URL)");
        }
        for (String insecure : new String[] {"tlsallowinvalidcertificates", "tlsallowinvalidhostnames", "tlsinsecure",
                "sslinvalidhostnameallowed"}) {
            if ("true".equalsIgnoreCase(query.get(insecure))) {
                throw refuse(setting, "turns off certificate or host name checking (" + insecure + ")");
            }
        }
    }

    /** {@code rediss://host:6380}: the scheme that means TLS. */
    public static void redis(String setting, String uri, boolean development) {
        if (skip(uri, development)) {
            return;
        }
        if (!uri.regionMatches(true, 0, "rediss://", 0, 9)) {
            throw refuse(setting, "does not use TLS (use rediss://)");
        }
    }

    /** {@code pulsar+ssl://host:6651} or {@code https://host:8443}. */
    public static void pulsar(String setting, String url, boolean development) {
        if (skip(url, development)) {
            return;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("pulsar+ssl://") && !lower.startsWith("https://")) {
            throw refuse(setting, "does not use TLS (use pulsar+ssl:// or https://)");
        }
        if ("true".equalsIgnoreCase(query(url).get("allowinsecureconnection"))) {
            throw refuse(setting, "accepts any certificate");
        }
    }

    /** Keycloak, object storage and any other HTTP peer: {@code https://} only. */
    public static void https(String setting, String url, boolean development) {
        if (skip(url, development)) {
            return;
        }
        if (!url.regionMatches(true, 0, "https://", 0, 8)) {
            throw refuse(setting, "does not use https");
        }
    }

    private static boolean skip(String value, boolean development) {
        return value == null || value.isBlank() || development;
    }

    private static void verifyFull(String setting, String mode) {
        if (mode == null) {
            throw refuse(setting, "does not ask for TLS (sslmode=verify-full)");
        }
        String normalised = mode.toLowerCase(Locale.ROOT).replace("_", "-");
        if (!normalised.equals("verify-full")) {
            throw refuse(setting, "uses sslmode=" + normalised + "; only verify-full checks the certificate chain and the host name");
        }
    }

    /** The options after the first {@code ?}, lower-cased names; a value may be empty. Never throws on a malformed URL. */
    private static Map<String, String> query(String url) {
        Map<String, String> options = new TreeMap<>();
        int q = url.indexOf('?');
        if (q < 0) {
            return options;
        }
        for (String pair : url.substring(q + 1).split("[&;]")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = (eq < 0 ? pair : pair.substring(0, eq)).toLowerCase(Locale.ROOT);
            options.put(name, eq < 0 ? "" : pair.substring(eq + 1));
        }
        return options;
    }

    private static IllegalStateException refuse(String setting, String why) {
        return new IllegalStateException("The connection setting " + setting + " " + why
                + ": a datastore is reached over TLS with the certificate verified (transport standard); a development run is the only exception");
    }
}
