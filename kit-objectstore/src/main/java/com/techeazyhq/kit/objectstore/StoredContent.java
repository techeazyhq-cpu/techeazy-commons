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

import java.util.Objects;

/**
 * An object read back: what is known of it and its content, which has already been checked against the SHA-256 it was written
 * with. {@link #toString()} never holds the content.
 */
public final class StoredContent {

    private final StoredObject object;
    private final byte[] content;

    public StoredContent(StoredObject object, byte[] content) {
        this.object = Objects.requireNonNull(object, "object");
        this.content = Objects.requireNonNull(content, "content").clone();
    }

    public StoredObject object() {
        return object;
    }

    /** A copy of the content. */
    public byte[] content() {
        return content.clone();
    }

    @Override
    public String toString() {
        return "StoredContent[" + object.key() + ", " + object.size() + " bytes, " + object.sha256() + "]";
    }
}
