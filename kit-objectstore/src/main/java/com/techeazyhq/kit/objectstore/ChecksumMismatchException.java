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
 * Content and its SHA-256 disagree. On a write ({@link Stage#WRITE}) the content is not the one the caller meant to send, and
 * nothing was stored: send it again. On a read ({@link Stage#READ}) the stored content is no longer what was written, damaged or
 * altered, and it is not handed out: an incident, not a retry. The message names the key, never the content.
 */
public final class ChecksumMismatchException extends RuntimeException {

    /** Where the mismatch was found. */
    public enum Stage {
        WRITE, READ
    }

    private final Stage stage;
    private final ObjectKey key;

    public ChecksumMismatchException(Stage stage, ObjectKey key) {
        super(Objects.requireNonNull(stage, "stage") == Stage.WRITE
                ? "The content sent for " + key + " does not have the SHA-256 that was declared; nothing was stored"
                : "The content stored at " + key + " no longer has the SHA-256 it was written with", null, false, false);
        this.stage = stage;
        this.key = Objects.requireNonNull(key, "key");
    }

    public Stage stage() {
        return stage;
    }

    public ObjectKey key() {
        return key;
    }
}
