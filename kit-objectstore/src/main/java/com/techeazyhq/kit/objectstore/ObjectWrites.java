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

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** The rules of {@link ObjectStore#put} that do not depend on where objects are kept, so every adapter applies the same ones. */
public final class ObjectWrites {

    /** {@code type/subtype}, lower case, without parameters: what a browser is told when the object is served back. */
    private static final Pattern MEDIA_TYPE = Pattern.compile("[a-z0-9][a-z0-9!#$&^_.+-]{0,63}/[a-z0-9][a-z0-9!#$&^_.+-]{0,63}");

    private ObjectWrites() {
    }

    /**
     * Checks a write before anything is sent to storage, and answers the media type in the form it is stored in.
     *
     * @throws IllegalArgumentException when the media type is not {@code type/subtype}, or the content is empty or above
     *     {@link ObjectStore#MAX_BYTES}
     * @throws ChecksumMismatchException ({@link ChecksumMismatchException.Stage#WRITE}) when the content does not have the
     *     SHA-256 {@code expected}
     */
    public static String check(ObjectKey key, String contentType, Sha256 expected, byte[] content) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(contentType, "contentType");
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(content, "content");
        String type = contentType.strip().toLowerCase(Locale.ROOT);
        if (!MEDIA_TYPE.matcher(type).matches()) {
            throw new IllegalArgumentException("A content type is type/subtype, such as application/pdf");
        }
        if (content.length == 0 || content.length > ObjectStore.MAX_BYTES) {
            throw new IllegalArgumentException("An object has 1 to " + ObjectStore.MAX_BYTES + " bytes");
        }
        if (!expected.matches(content)) {
            throw new ChecksumMismatchException(ChecksumMismatchException.Stage.WRITE, key);
        }
        return type;
    }
}
