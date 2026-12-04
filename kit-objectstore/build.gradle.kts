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

// Tenant-scoped object storage with verified checksums: the ObjectStore port (a tenant's files, such as onboarding documents,
// uploads and reports) and its S3 adapter. Every object is filed under its tenant; a write is accepted only when the content
// matches the SHA-256 the caller declared, and is written once; a read is answered only when the content still matches the
// SHA-256 it was written with. The S3 adapter talks to any S3 API (a cloud's object storage, or Versity Gateway on a laptop and
// in the tests). Test fixtures: an in-memory store for a product's tests and the contract every adapter passes. First used by
// OneGreenHealth.
plugins {
    id("java-library")
    id("java-test-fixtures")
}

dependencies {
    api("io.projectreactor:reactor-core:3.8.8")
    // the S3 adapter: the AWS SDK's asynchronous client, which any S3 API server answers
    api(platform("software.amazon.awssdk:bom:2.59.16"))
    api("software.amazon.awssdk:s3")

    testImplementation(project(":kit-test"))
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.projectreactor:reactor-test:3.8.8")

    testFixturesApi(platform("org.junit:junit-bom:5.14.4"))
    testFixturesApi("org.junit.jupiter:junit-jupiter-api")
    testFixturesApi("io.projectreactor:reactor-test:3.8.8")
}
