// Copyright 2026 Vasantha Kumar
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// @author Vasantha Kumar <vasantha.kumar@hotmail.com>

// The key service over OpenBao's Transit engine (the open-source KMS): per-tenant keys that never leave OpenBao, versioned and
// rotated, with rewrap inside OpenBao and old versions retired, a blind-index key per tenant that rotation does not change, and
// destruction for crypto-shredding. Implements kit-fieldcrypt's KeyEncryptionKeys (sealing, for a service) and KeyAdministration
// (the keys' life, for the key service), each meant for a token with only its own rights: the two policies ship with the module.
// Plain JDK HTTP client and Jackson, no Spring. Cloud KMS adapters (AWS, Azure, GCP) implement the same two ports. First used by
// OneGreenHealth.
plugins {
    id("java-library")
}

dependencies {
    api(project(":kit-fieldcrypt"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.21.7")

    testImplementation(testFixtures(project(":kit-fieldcrypt")))
    testImplementation(project(":kit-test"))
    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.projectreactor:reactor-test:3.8.8")
}
