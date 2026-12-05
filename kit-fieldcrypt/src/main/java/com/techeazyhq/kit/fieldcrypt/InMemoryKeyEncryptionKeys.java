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

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import reactor.core.publisher.Mono;

/**
 * The reference {@link KeyEncryptionKeys} and {@link KeyAdministration}, in memory, for tests and local runs. It behaves as the KMS
 * adapters do: versioned keys, rotation, rewrap, retiring old versions, a blind-index secret that does not change on rotation, and
 * destruction. Keys are created on first use (a KMS adapter needs {@link #create} first) and are lost when the process ends, so it
 * must never hold data that has to outlive the process. Thread-safe.
 *
 * <p>A wrapped data key is {@code version (4 bytes) | nonce (12) | AES-256-GCM of the data key}, the context authenticated with it.
 */
public final class InMemoryKeyEncryptionKeys implements KeyEncryptionKeys, KeyAdministration {

    private static final int VERSION_BYTES = 4;
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BYTES = 16;

    /** One key: its versions (index 0 is version 1), the oldest that still opens, and the blind-index secret. */
    private static final class Key {
        final List<byte[]> versions = new ArrayList<>();
        int oldestReadable = 1;
        final byte[] indexSecret;

        Key(SecureRandom random) {
            versions.add(fresh(random));
            indexSecret = fresh(random);
        }
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Key> keys = new ConcurrentHashMap<>();
    private final Set<String> destroyed = ConcurrentHashMap.newKeySet();

    @Override
    public Mono<byte[]> wrap(String keyId, byte[] dataKey, byte[] context) {
        Objects.requireNonNull(keyId, "keyId");
        return Mono.fromSupplier(() -> {
            Key key = live(keyId, true);
            synchronized (key) {
                int version = key.versions.size();
                return seal(key.versions.get(version - 1), version, dataKey, context);
            }
        });
    }

    @Override
    public Mono<byte[]> unwrap(String keyId, byte[] wrapped, byte[] context) {
        return Mono.fromSupplier(() -> {
            Key key = live(keyId, false);
            if (wrapped.length < VERSION_BYTES + NONCE_BYTES + TAG_BYTES) {
                throw new IllegalArgumentException("bad wrapped key");
            }
            int version = ByteBuffer.wrap(wrapped, 0, VERSION_BYTES).getInt();
            byte[] kek;
            synchronized (key) {
                if (version < key.oldestReadable || version > key.versions.size()) {
                    throw new IllegalArgumentException("bad wrapped key");
                }
                kek = key.versions.get(version - 1);
            }
            byte[] nonce = Arrays.copyOfRange(wrapped, VERSION_BYTES, VERSION_BYTES + NONCE_BYTES);
            byte[] sealed = Arrays.copyOfRange(wrapped, VERSION_BYTES + NONCE_BYTES, wrapped.length);
            try {
                return gcm(Cipher.DECRYPT_MODE, kek, nonce, aad(version, context), sealed);
            } catch (GeneralSecurityException e) {
                throw new IllegalArgumentException("bad wrapped key");
            }
        });
    }

    @Override
    public Mono<byte[]> derive(String keyId, String label) {
        return Mono.fromSupplier(() -> {
            Key key = live(keyId, true);
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key.indexSecret, "HmacSHA256"));
                return mac.doFinal(("derive:" + label).getBytes(StandardCharsets.UTF_8));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    @Override
    public Mono<Void> create(String keyId) {
        return Mono.fromRunnable(() -> live(Objects.requireNonNull(keyId, "keyId"), true));
    }

    @Override
    public Mono<Integer> rotate(String keyId) {
        return Mono.fromSupplier(() -> {
            Key key = live(keyId, false);
            synchronized (key) {
                key.versions.add(fresh(random));
                return key.versions.size();
            }
        });
    }

    @Override
    public Mono<KeyVersions> versions(String keyId) {
        return Mono.fromSupplier(() -> {
            Key key = live(keyId, false);
            synchronized (key) {
                return new KeyVersions(key.versions.size(), key.oldestReadable);
            }
        });
    }

    @Override
    public Mono<Void> retireBefore(String keyId, int version) {
        return Mono.fromRunnable(() -> {
            Key key = live(keyId, false);
            synchronized (key) {
                if (version < 1 || version > key.versions.size()) {
                    throw new IllegalArgumentException("a key retires versions below one it has");
                }
                for (int v = key.oldestReadable; v < version; v++) {
                    Arrays.fill(key.versions.get(v - 1), (byte) 0);
                }
                key.oldestReadable = Math.max(key.oldestReadable, version);
            }
        });
    }

    /** Crypto-shredding: the key is destroyed, and every value sealed under it is unreadable from now on. */
    @Override
    public Mono<Void> destroy(String keyId) {
        return Mono.fromRunnable(() -> {
            destroyed.add(keyId);
            Key gone = keys.remove(keyId);
            if (gone != null) {
                synchronized (gone) {
                    gone.versions.forEach(v -> Arrays.fill(v, (byte) 0));
                    Arrays.fill(gone.indexSecret, (byte) 0);
                }
            }
        });
    }

    private Key live(String keyId, boolean createIfMissing) {
        if (destroyed.contains(keyId)) {
            throw new KeyDestroyedException(keyId);
        }
        Key key = createIfMissing ? keys.computeIfAbsent(keyId, id -> new Key(random)) : keys.get(keyId);
        if (key == null) {
            // never created: nothing was ever sealed under it, so nothing opens
            throw new KeyDestroyedException(keyId);
        }
        return key;
    }

    private byte[] seal(byte[] kek, int version, byte[] dataKey, byte[] context) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] sealed = gcm(Cipher.ENCRYPT_MODE, kek, nonce, aad(version, context), dataKey);
            return ByteBuffer.allocate(VERSION_BYTES + NONCE_BYTES + sealed.length).putInt(version).put(nonce).put(sealed).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The version is authenticated too, so a wrapped key relabelled with another version does not open. */
    private static byte[] aad(int version, byte[] context) {
        return ByteBuffer.allocate(VERSION_BYTES + context.length).putInt(version).put(context).array();
    }

    private static byte[] fresh(SecureRandom random) {
        byte[] key = new byte[32];
        random.nextBytes(key);
        return key;
    }

    private static byte[] gcm(int mode, byte[] key, byte[] nonce, byte[] aad, byte[] input) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(aad);
        return cipher.doFinal(input);
    }
}
