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

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A SHA-256 digest, written as 64 lower-case hexadecimal characters (as {@code sha256sum} prints it). Two are equal when the
 * digests are.
 */
public record Sha256(String hex) {

    private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

    public Sha256 {
        Objects.requireNonNull(hex, "hex");
        if (!HEX.matcher(hex).matches()) {
            throw new IllegalArgumentException("A SHA-256 is 64 lower-case hexadecimal characters");
        }
    }

    /** The digest of {@code content}. */
    public static Sha256 of(byte[] content) {
        try {
            return new Sha256(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime has SHA-256", e);
        }
    }

    /**
     * The digest written as {@code value}: 64 hexadecimal characters in either case, as a person or a tool may send it.
     *
     * @throws IllegalArgumentException when it is not one
     */
    public static Sha256 parse(String value) {
        Objects.requireNonNull(value, "value");
        return new Sha256(value.strip().toLowerCase(java.util.Locale.ROOT));
    }

    /** The same digest in base64, as the S3 API's {@code x-amz-checksum-sha256} carries it. */
    public String base64() {
        return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hex));
    }

    /** Whether {@code content} has this digest. */
    public boolean matches(byte[] content) {
        return MessageDigest.isEqual(HexFormat.of().parseHex(hex), HexFormat.of().parseHex(of(content).hex));
    }

    @Override
    public String toString() {
        return "sha256:" + hex;
    }
}
