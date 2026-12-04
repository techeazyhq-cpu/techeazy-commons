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

package com.techeazyhq.kit.objectstore;

import reactor.core.publisher.Mono;

/**
 * A tenant's files: the one boundary a product's services use to keep and read back objects such as onboarding documents,
 * uploads and reports. Every object is under its tenant ({@link ObjectKey}).
 *
 * <p>Integrity is checked at both ends. A write names the SHA-256 the caller expects and is refused, with nothing stored, when the
 * content does not have it ({@link ChecksumMismatchException}). A read checks the content against the SHA-256 it was written with and
 * is refused when it no longer matches, so damaged or altered content is never handed out as the original.
 *
 * <p>An object is written once. Writing the same content to the same key again is answered as the first write was (a retry is
 * safe); different content to a used key is refused ({@link ObjectExistsException}). A store that cannot be reached, or fails,
 * answers {@link ObjectStoreUnavailableException}: try again later, with the same key and content.
 *
 * <p>Content is held in memory, up to {@link #MAX_BYTES}: documents, not media. Large studies (imaging) are kept elsewhere.
 */
public interface ObjectStore {

    /** The largest object: 64 MiB. */
    int MAX_BYTES = 64 * 1024 * 1024;

    /**
     * Keeps {@code content} at {@code key}, if it has the SHA-256 {@code expected}.
     *
     * @param contentType the media type, such as {@code application/pdf}, as it will be served back
     */
    Mono<StoredObject> put(ObjectKey key, String contentType, Sha256 expected, byte[] content);

    /** The object at {@code key} with its content, checked against its SHA-256; empty when there is none. */
    Mono<StoredContent> get(ObjectKey key);

    /** What is known of the object at {@code key}, without reading its content; empty when there is none. */
    Mono<StoredObject> stat(ObjectKey key);

    /** Removes the object at {@code key}. Completes the same when there was none. */
    Mono<Void> delete(ObjectKey key);
}
