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

// Identity detectors over authentication and role-change events (OneGreenHealth AD-01 to AD-03) and others. Pure Java.
plugins {
    id("java-library")
}

dependencies {
    api(project(":kit-detect"))
    api(project(":kit-access"))
    api(project(":kit-request-context"))
    api(project(":kit-web"))
    api(project(":kit-notify"))

    compileOnly("org.springframework.boot:spring-boot-starter-webflux:4.0.10")

    testImplementation("org.springframework.boot:spring-boot-starter-webflux:4.0.10")
    testImplementation("org.springframework.boot:spring-boot-jackson2:4.0.10")
    testImplementation("org.springframework:spring-test:7.0.10")
    testImplementation("io.projectreactor:reactor-test:3.8.8")
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
