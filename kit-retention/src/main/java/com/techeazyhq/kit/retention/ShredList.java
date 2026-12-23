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

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * The ids of every key destroyed to erase something, append-only. It must be kept apart from what it protects: in a store that a
 * restore of the data or of the key service does not roll back.
 */
public interface ShredList {

    /** Records that {@code keyId} is to be destroyed. Recording it again changes nothing. */
    Mono<Void> record(String keyId);

    Flux<String> all();
}
