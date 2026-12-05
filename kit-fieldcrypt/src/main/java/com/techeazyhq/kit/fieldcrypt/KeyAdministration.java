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


package com.techeazyhq.kit.fieldcrypt;

import reactor.core.publisher.Mono;

/**
 * The life of a per-tenant key in the key service: created when the tenant is, rotated on a schedule, its old versions retired once
 * every value has been rewrapped, and destroyed to erase the tenant (crypto-shredding). Kept apart from {@link KeyEncryptionKeys} so a
 * service that only seals and opens fields holds no right to create, rotate or destroy keys: a KMS adapter is given a token that can
 * do one or the other.
 */
public interface KeyAdministration {

    /** Creates the key {@code keyId} if it does not exist; an existing key is left as it is. */
    Mono<Void> create(String keyId);

    /** Makes a new current version of the key and answers its number: new wraps use it, older versions still open. */
    Mono<Integer> rotate(String keyId);

    /** The key's current version and the oldest version that still opens. */
    Mono<KeyVersions> versions(String keyId);

    /**
     * Retires every version below {@code version}: a data key wrapped under one no longer opens. Call it once every stored value has
     * been rewrapped ({@link FieldCipher#rewrap}); a version above the current one is refused.
     */
    Mono<Void> retireBefore(String keyId, int version);

    /** Destroys the key, every version of it: every value sealed under it, and every backup of those values, is erased. */
    Mono<Void> destroy(String keyId);
}
