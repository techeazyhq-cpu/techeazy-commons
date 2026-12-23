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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Collections;
import java.util.HexFormat;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The certificate of one erasure (OneGreenHealth #379): what was erased, on whose request, when, how many records each store erased and
 * what was kept, with the ground it was kept on. Ids, codes, counts and times only: the certificate outlives the data and holds none of
 * it. {@code seal} is a keyed hash over every other field, so a certificate that was altered, or was not issued by the holder of the key,
 * does not verify.
 */
public record ErasureCertificate(UUID id, String scope, UUID tenantId, String requestedBy, Instant erasedAt, Instant issuedAt,
        SortedMap<String, Long> erasedByHook, SortedMap<String, String> retained, String seal) {

    public ErasureCertificate {
        erasedByHook = Collections.unmodifiableSortedMap(new TreeMap<>(erasedByHook));
        retained = Collections.unmodifiableSortedMap(new TreeMap<>(retained));
    }

    /**
     * The text that is sealed: every field but the seal, one to a line, maps in key order. Each value is a reference or a number, none of
     * which holds a line break or {@code =}, so two different certificates never give the same text.
     */
    String canonical() {
        StringBuilder text = new StringBuilder("erasure-certificate.v1\n");
        text.append(id).append('\n').append(scope).append('\n').append(tenantId).append('\n').append(requestedBy).append('\n')
                .append(erasedAt).append('\n').append(issuedAt).append('\n');
        erasedByHook.forEach((hook, count) -> text.append("erased ").append(hook).append('=').append(count).append('\n'));
        retained.forEach((what, why) -> text.append("retained ").append(what).append('=').append(why).append('\n'));
        return text.toString();
    }

    /** A short fingerprint of the certificate's content, to quote in correspondence; it proves nothing on its own. */
    public String fingerprint() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, String> checked(Map<String, String> retained) {
        retained.forEach((what, why) -> {
            if (!ErasureScope.REFERENCE.matcher(what).matches() || !ErasureScope.REFERENCE.matcher(why).matches()) {
                throw new IllegalArgumentException("what is retained, and why, are codes");
            }
        });
        return retained;
    }
}
