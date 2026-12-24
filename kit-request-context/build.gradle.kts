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

// Who is calling, for the life of one request (WebFlux): the claims of the verified token, the correlation id and the token
// itself in the Reactor context, a filter that puts them there, and outbound HTTP that is HTTPS and HTTP/2 only and relays the
// caller's token, correlation id and purpose of use to internal hosts only. Like kit-web, Spring Boot is the product's to
// provide. First used by OneGreenHealth.
plugins {
    id("java-library")
}

dependencies {
    api(project(":kit-claims"))
    api(project(":kit-consent-web"))

    compileOnly("org.springframework.boot:spring-boot-starter-webflux:4.0.10")
    compileOnly("org.springframework.boot:spring-boot-starter-oauth2-resource-server:4.0.10")

    testImplementation("org.springframework.boot:spring-boot-starter-webflux:4.0.10")
    testImplementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server:4.0.10")
    testImplementation("org.springframework.boot:spring-boot-jackson2:4.0.10")
    testImplementation("org.springframework:spring-test:7.0.10")
    testImplementation("io.projectreactor:reactor-test:3.8.8")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
