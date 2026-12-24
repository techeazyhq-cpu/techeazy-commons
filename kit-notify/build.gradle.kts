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

// The Notification Port: how a product's services send an SMS, e-mail, WhatsApp message or app push through the TechEazyHQ
// notification-service (https://github.com/techeazyhq-cpu/notification-service), and the client-API adapter: signed requests,
// an Idempotency-Key on every send, and retries only when repeating is safe and useful (429, 5xx, timeouts). Test fixtures: a
// recording port for a product's tests and the contract every adapter passes. First used by OneGreenHealth.
plugins {
    id("java-library")
    id("java-test-fixtures")
}

dependencies {
    api("io.projectreactor:reactor-core:3.8.8")
    // the adapter is a WebClient call: a product on WebFlux brings it, the port alone does not need it
    compileOnly("org.springframework.boot:spring-boot-starter-webflux:4.0.10")

    testImplementation("org.springframework.boot:spring-boot-starter-webflux:4.0.10")
    testImplementation("org.springframework.boot:spring-boot-jackson2:4.0.10")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.projectreactor:reactor-test:3.8.8")

    testFixturesApi(platform("org.junit:junit-bom:5.14.4"))
    testFixturesApi("org.junit.jupiter:junit-jupiter-api")
    testFixturesApi("io.projectreactor:reactor-test:3.8.8")
}
