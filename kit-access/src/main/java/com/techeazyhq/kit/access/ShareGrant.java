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

package com.techeazyhq.kit.access;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A time-boxed link that lets someone read a named part of a person's records: an access grant the person gives and can take back, not a
 * consent. Only a digest of the link's secret is kept, and every attempt is logged, refused ones too.
 */
public final class ShareGrant {

    /** No grant lasts longer. */
    public static final Duration LONGEST = Duration.ofDays(30);

    public enum Answer {
        ALLOWED, WRONG_SECRET, EXPIRED, REVOKED, OUT_OF_SCOPE
    }

    /** One attempt to use the link; {@code viewerRef} says who or what tried, as far as it is known. */
    public record Access(String viewerRef, String item, Answer answer, Instant at) {
    }

    private final String shareRef;
    private final String subjectRef;
    private final Set<String> scope;
    private final byte[] secretDigest;
    private final Instant expiresAt;
    private final List<Access> log = new ArrayList<>();
    private Instant revokedAt;

    /** {@code secret} goes into the link or QR code and is not kept. It must come from a secure random source. */
    public ShareGrant(String shareRef, String subjectRef, Set<String> scope, String secret, Duration validFor, Instant at) {
        this.shareRef = Objects.requireNonNull(shareRef, "shareRef");
        this.subjectRef = Objects.requireNonNull(subjectRef, "subjectRef");
        this.scope = Set.copyOf(scope);
        if (this.scope.isEmpty()) {
            throw new IllegalArgumentException("a share names what it opens");
        }
        if (secret.length() < 22) {
            throw new IllegalArgumentException("a share secret carries at least 128 bits");
        }
        if (validFor.isNegative() || validFor.isZero() || validFor.compareTo(LONGEST) > 0) {
            throw new IllegalArgumentException("a share lasts more than nothing and at most " + LONGEST.toDays() + " days");
        }
        this.secretDigest = digest(secret);
        this.expiresAt = at.plus(validFor);
    }

    public synchronized Answer open(String secret, String item, String viewerRef, Instant at) {
        Answer answer;
        if (!MessageDigest.isEqual(secretDigest, digest(secret))) {
            answer = Answer.WRONG_SECRET;
        } else if (revokedAt != null) {
            answer = Answer.REVOKED;
        } else if (!at.isBefore(expiresAt)) {
            answer = Answer.EXPIRED;
        } else {
            answer = scope.contains(item) ? Answer.ALLOWED : Answer.OUT_OF_SCOPE;
        }
        log.add(new Access(viewerRef, item, answer, at));
        return answer;
    }

    public synchronized void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = Objects.requireNonNull(at, "at");
        }
    }

    /** What the person sees: every attempt, in order. */
    public synchronized List<Access> log() {
        return List.copyOf(log);
    }

    public String shareRef() {
        return shareRef;
    }

    public String subjectRef() {
        return subjectRef;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    private static byte[] digest(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)))
                    .getBytes(StandardCharsets.US_ASCII);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }
}
