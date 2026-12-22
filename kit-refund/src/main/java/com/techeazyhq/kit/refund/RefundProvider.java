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

package com.techeazyhq.kit.refund;

import reactor.core.publisher.Mono;

/** The payment provider. It must itself treat {@code key} as an idempotency key, as payment gateways do. */
public interface RefundProvider {

    /** What the provider says of a refund. {@code NOT_FOUND}: it never received the key. */
    enum Outcome {
        SUCCEEDED, FAILED, PENDING, NOT_FOUND
    }

    record Answer(Outcome outcome, String providerRef) {
    }

    /** Asks for the refund. An error or a timeout means the outcome is not known. */
    Mono<Answer> refund(Refund refund);

    /** What became of the refund sent with this key. */
    Mono<Answer> status(String key);
}
