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

// The audit trail: one record of ids and codes for every access a product's access policy says must be audited (who, which tenant,
// what action on which kind of resource, for what purpose), a port to keep it, and the hash chain that makes a trail tamper-evident
// (a changed, removed or reordered record breaks the chain at that point). The obligation handler meets the policy's `audit`
// obligation through the PEP, so an access whose record cannot be kept does not proceed. A record holds no free text: a value with
// a space or an @ is refused, so no name, note or e-mail address reaches the trail. First used by OneGreenHealth.
plugins {
    id("java-library")
    id("java-test-fixtures")
}

dependencies {
    api("io.projectreactor:reactor-core:3.8.8")
    // the obligation handler meets kit-access's `audit` obligation
    api(project(":kit-access"))

    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.projectreactor:reactor-test:3.8.8")

    // the contract every audit trail passes (AuditTrailContract), for a store's own tests
    testFixturesApi(platform("org.junit:junit-bom:5.14.4"))
    testFixturesApi("org.junit.jupiter:junit-jupiter-api")
}
