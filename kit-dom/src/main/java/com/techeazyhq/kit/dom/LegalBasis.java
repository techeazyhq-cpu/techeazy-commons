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


package com.techeazyhq.kit.dom;

/**
 * Why a service may process the personal data a {@link GuardedData} port reaches (DPDPA 2023). {@link #CONSENT} is the rule: the
 * data principal agreed to the purpose, so every call is checked against their consent. The others are the legitimate uses the Act
 * allows without consent; a port declaring one is not checked against consent, so each one is reviewed and recorded by the
 * Architecture &amp; Compliance Office (the service's architecture test lists them, see {@code GuardedDataRule}).
 */
public enum LegalBasis {

    /** The data principal consented to the purpose. The consent check is required. */
    CONSENT,

    /** For the purposes of employment, or to provide a service to the employer (DPDPA s.7(i)): staff and practitioner records. */
    EMPLOYMENT,

    /** To comply with a law, a judgment or an order in India (DPDPA s.7(d), (e)). */
    LEGAL_OBLIGATION
}
