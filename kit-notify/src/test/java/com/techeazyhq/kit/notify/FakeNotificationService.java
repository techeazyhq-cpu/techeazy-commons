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


package com.techeazyhq.kit.notify;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * notification-service's client API as far as a sender sees it, on the JDK's HTTP server: the API key, the signature
 * (checked like the service does), idempotency by key and content, and answers a test can queue (a 503, a 429 with
 * Retry-After, a slow answer).
 */
final class FakeNotificationService implements AutoCloseable {

    record Received(Map<String, String> headers, String body) { }

    record Scripted(int status, String body, String retryAfter, long delayMillis) { }

    static final String KEY = "nsk_test_key";
    static final String SECRET = "nss_test_secret";

    private final HttpServer server;
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private final Deque<Scripted> script = new ArrayDeque<>();
    private final Map<String, String[]> idempotency = new ConcurrentHashMap<>();
    private final RequestSigner verifier = new RequestSigner(SECRET, Clock.systemUTC());

    FakeNotificationService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/notifications", this::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
    }

    String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    synchronized void then(int status, String body, String retryAfter, long delayMillis) {
        script.add(new Scripted(status, body, retryAfter, delayMillis));
    }

    List<Received> received() {
        return received;
    }

    private void handle(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> headers = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ex.getRequestHeaders().forEach((k, v) -> headers.put(k, v.get(0)));
        received.add(new Received(headers, body));
        Scripted next;
        synchronized (this) {
            next = script.poll();
        }
        if (next != null) {
            if (next.delayMillis() > 0) {
                sleep(next.delayMillis());
            }
            if (next.retryAfter() != null) {
                ex.getResponseHeaders().add("Retry-After", next.retryAfter());
            }
            reply(ex, next.status(), next.body());
            return;
        }
        if (!KEY.equals(headers.get("X-API-Key"))) {
            reply(ex, 401, "{\"code\":\"UNAUTHORIZED\",\"errorId\":\"NS-2001\"}");
            return;
        }
        String signature = headers.get("X-Signature");
        if (signature != null && !signature.equals(verifier.sign(headers.get("X-Signature-Timestamp"),
                headers.get("X-Signature-Nonce"), "POST", ex.getRequestURI().getRawPath(), ex.getRequestURI().getRawQuery(),
                body.getBytes(StandardCharsets.UTF_8)))) {
            reply(ex, 401, "{\"code\":\"SIGNATURE_INVALID\",\"errorId\":\"NS-2012\"}");
            return;
        }
        String key = headers.get("Idempotency-Key");
        String[] earlier = key == null ? null : idempotency.get(key);
        if (earlier != null) {
            if (!earlier[0].equals(body)) {
                reply(ex, 422, "{\"code\":\"IDEMPOTENCY_KEY_REUSED\",\"errorId\":\"NS-3009\",\"message\":\"x\"}");
            } else {
                reply(ex, 202, "{\"requestId\":\"" + earlier[1] + "\",\"messageIds\":[\"m-1\"],\"idempotentReplay\":true}");
            }
            return;
        }
        String id = UUID.randomUUID().toString();
        if (key != null) {
            idempotency.put(key, new String[] {body, id});
        }
        reply(ex, 202, "{\"requestId\":\"" + id + "\",\"messageIds\":[\"m-1\"],\"idempotentReplay\":false}");
    }

    private static void reply(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
