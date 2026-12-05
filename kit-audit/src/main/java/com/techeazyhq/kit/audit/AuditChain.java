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

package com.techeazyhq.kit.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;

/**
 * Makes a trail tamper-evident. Each chain (a tenant's, or the platform's) is a sequence of records where each record's hash is
 * SHA-256 over the previous record's hash and the record itself ({@link #canonical}): changing, removing, inserting or reordering a
 * record breaks the chain at that point, and a {@link Verifier} names the first sequence where it breaks.
 *
 * <p>The hash shows that a trail is <i>consistent</i>, not that nobody rebuilt it from the start: keep the head of each chain (its
 * sequence and hash) somewhere the writer cannot change as well, such as a write-once copy, to make a rebuilt chain show.
 */
public final class AuditChain {

    /** The previous hash of a chain's first record: 64 zeros. */
    public static final String GENESIS = "0".repeat(64);

    private AuditChain() {
    }

    /**
     * The exact text a record's hash covers: one {@code name=value} line per field, in a fixed order, an absent value empty.
     * Unambiguous because no value can hold a line break or an {@code =} (record values are tokens).
     */
    public static String canonical(AuditRecord r) {
        return "v=1\n"
                + "id=" + r.id() + "\n"
                + "occurredAt=" + r.occurredAt() + "\n"
                + "tenantId=" + (r.tenantId() == null ? "" : r.tenantId()) + "\n"
                + "actor=" + r.actor() + "\n"
                + "action=" + r.action() + "\n"
                + "resourceType=" + r.resourceType() + "\n"
                + "resourceId=" + nullToEmpty(r.resourceId()) + "\n"
                + "purpose=" + nullToEmpty(r.purpose()) + "\n"
                + "outcome=" + r.outcome() + "\n"
                + "source=" + r.source() + "\n"
                + "correlationId=" + nullToEmpty(r.correlationId()) + "\n";
    }

    /** The hash of {@code record} following a record whose hash is {@code previousHash}: lower-case hex SHA-256. */
    public static String link(String previousHash, AuditRecord record) {
        if (previousHash == null || !previousHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("previousHash is 64 lower-case hex digits");
        }
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(previousHash.getBytes(StandardCharsets.US_ASCII));
            sha.update((byte) '\n');
            sha.update(canonical(record).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }

    /** The record that follows {@code previous} (null for a chain's first). */
    public static ChainedRecord next(ChainedRecord previous, AuditRecord record) {
        long sequence = previous == null ? 1 : previous.sequence() + 1;
        String previousHash = previous == null ? GENESIS : previous.hash();
        return new ChainedRecord(sequence, record, previousHash, link(previousHash, record));
    }

    /** Checks a whole chain, in order. Empty when it holds; otherwise where it first breaks. */
    public static Optional<Break> verify(Iterable<ChainedRecord> chain) {
        Verifier verifier = new Verifier();
        for (ChainedRecord r : chain) {
            Optional<Break> broken = verifier.accept(r);
            if (broken.isPresent()) {
                return broken;
            }
        }
        return Optional.empty();
    }

    /** Where a chain breaks: the sequence of the first record that does not hold, and why. */
    public record Break(long sequence, Kind kind) {

        public enum Kind {
            /** A record is missing before this one, or the sequence goes backwards or repeats. */
            GAP,
            /** This record's previous hash is not the hash of the record before it (one was removed, inserted or reordered). */
            BROKEN_LINK,
            /** This record's hash is not the hash of its content: the record was changed. */
            ALTERED,
            /** The record is in a chain that is not its own (another tenant's, or the platform's). */
            WRONG_CHAIN
        }
    }

    /**
     * Checks a chain one record at a time, in sequence order, from its first record (for a chain too long to hold in memory).
     * After the first break it reports that break again for every record.
     */
    public static final class Verifier {

        private final String chain;
        private ChainedRecord last;
        private Break broken;

        /** Checks a chain without checking which chain each record belongs to. */
        public Verifier() {
            this(null);
        }

        /** Checks the chain {@code chain} ({@link AuditRecord#chain()}): a record of another chain is a break. */
        public Verifier(String chain) {
            this.chain = chain;
        }

        public Optional<Break> accept(ChainedRecord r) {
            Objects.requireNonNull(r, "record");
            if (broken == null) {
                broken = check(r);
                last = r;
            }
            return Optional.ofNullable(broken);
        }

        /** How many records held, and the hash of the last of them: the chain's head as far as it was checked. */
        public long sequence() {
            return broken != null ? broken.sequence() - 1 : last == null ? 0 : last.sequence();
        }

        private Break check(ChainedRecord r) {
            long expected = last == null ? 1 : last.sequence() + 1;
            if (r.sequence() != expected) {
                return new Break(expected, Break.Kind.GAP);
            }
            if (chain != null && !chain.equals(r.record().chain())) {
                return new Break(r.sequence(), Break.Kind.WRONG_CHAIN);
            }
            String previousHash = last == null ? GENESIS : last.hash();
            if (!previousHash.equals(r.previousHash())) {
                return new Break(r.sequence(), Break.Kind.BROKEN_LINK);
            }
            if (!link(previousHash, r.record()).equals(r.hash())) {
                return new Break(r.sequence(), Break.Kind.ALTERED);
            }
            return null;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
