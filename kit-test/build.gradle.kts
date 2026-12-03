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

plugins {
    id("java-library")
}

dependencies {
    api("com.tngtech.archunit:archunit-junit5:1.5.1")
    api(platform("org.testcontainers:testcontainers-bom:1.21.4"))
    api("org.testcontainers:junit-jupiter")
    api("org.testcontainers:postgresql")

    api(platform("org.junit:junit-bom:5.14.4"))
    api("org.junit.jupiter:junit-jupiter")
}

// The rule is tested against fixture classes that carry the real annotation.
dependencies {
    testImplementation(project(":kit-dom"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // PostgresRowLevelSecurityTest talks to a real PostgreSQL over JDBC
    testRuntimeOnly("org.postgresql:postgresql:42.7.14")
}
