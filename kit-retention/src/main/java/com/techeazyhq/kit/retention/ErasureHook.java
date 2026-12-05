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

package com.techeazyhq.kit.retention;

import reactor.core.publisher.Mono;

/**
 * What a service does to erase what it holds of a scope: delete its rows and documents, drop its read-model views, destroy its keys.
 * Each service that keeps personal data implements one; the retention engine (and, until it exists, an operator's tool) calls them all
 * through {@link Erasure}, which has checked the legal holds first.
 *
 * <p>A hook is idempotent: erasing what is already gone erases nothing and succeeds, so a failed erasure is simply run again. It answers
 * how many things it erased (rows, documents, keys), for the erasure's evidence; it never answers what they held.
 */
public interface ErasureHook {

    /** The hook's name in the evidence: a code, such as {@code ref.item} or {@code tenant-key}. */
    String name();

    /** Erases what this hook holds of {@code scope}; answers how many things it erased. */
    Mono<Long> erase(ErasureScope scope);
}
