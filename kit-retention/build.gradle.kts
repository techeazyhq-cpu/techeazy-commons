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

// Retention and erasure hooks (design and hooks only; the retention engine comes later): the scope of an erasure (a tenant, or one data
// subject in a tenant), a legal hold that stops any erasure it touches, the hook every service implements to erase what it holds, crypto-
// shredding as one such hook (destroying a key erases every value sealed under it, backups included), and one front door that checks the
// holds before it runs any hook and refuses when it cannot tell. First used by OneGreenHealth.
plugins {
    id("java-library")
}

dependencies {
    api("io.projectreactor:reactor-core:3.8.8")
    // crypto-shredding destroys keys through kit-fieldcrypt's KeyAdministration
    api(project(":kit-fieldcrypt"))

    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.projectreactor:reactor-test:3.8.8")
}
