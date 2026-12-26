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

package com.techeazyhq.kit.scan;

import java.util.Map;
import java.util.Optional;

/** Whether an uploaded file is of an accepted type, within the size, and really begins as files of that type do. */
public final class UploadedFile {

    private static final Map<String, byte[]> SIGNATURES = Map.of(
            "application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'},
            "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});

    public enum Refusal {
        TYPE_NOT_ALLOWED, EMPTY, TOO_LARGE, CONTENT_NOT_OF_TYPE
    }

    private UploadedFile() {
    }

    /** What is wrong with {@code content} sent as {@code mediaType} (lower case, no parameters); empty when nothing is. */
    public static Optional<Refusal> check(String mediaType, byte[] content, int maxBytes) {
        byte[] signature = mediaType == null ? null : SIGNATURES.get(mediaType);
        if (signature == null) {
            return Optional.of(Refusal.TYPE_NOT_ALLOWED);
        }
        if (content == null || content.length == 0) {
            return Optional.of(Refusal.EMPTY);
        }
        if (content.length > maxBytes) {
            return Optional.of(Refusal.TOO_LARGE);
        }
        if (content.length < signature.length) {
            return Optional.of(Refusal.CONTENT_NOT_OF_TYPE);
        }
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) {
                return Optional.of(Refusal.CONTENT_NOT_OF_TYPE);
            }
        }
        return Optional.empty();
    }
}
