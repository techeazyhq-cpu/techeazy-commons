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
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Where an object is kept: always under one tenant, then a path the product chooses ({@code facilities/<id>/documents/<id>}).
 *
 * <p>The tenant is not part of the path and cannot be put there: the stored key is {@code tenants/<tenant>/<path>}, built here
 * only, and a path is plain segments of letters, digits, {@code .}, {@code _} and {@code -}, never {@code .} or {@code ..} alone,
 * never empty. So no path names another tenant's object, climbs out of its own tenant, or reads differently on another server.
 * Choose paths from ids, never from names or what a person typed: a path is visible to whoever operates the storage.
 */
public record ObjectKey(UUID tenantId, String path) {

    /** At most this many characters in a path; S3 allows 1024 bytes for the whole key, which leaves room for the tenant. */
    public static final int MAX_PATH_LENGTH = 512;

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9._-]{1,128}");

    public ObjectKey {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(path, "path");
        if (path.isEmpty() || path.length() > MAX_PATH_LENGTH) {
            throw new IllegalArgumentException("An object path has 1 to " + MAX_PATH_LENGTH + " characters");
        }
        for (String segment : path.split("/", -1)) {
            if (!SEGMENT.matcher(segment).matches() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException(
                        "An object path is segments of letters, digits, '.', '_' and '-' joined by '/', never '.' or '..' alone");
            }
        }
    }

    /** The key on the storage server: the tenant first, so one tenant's objects share a prefix no other tenant's do. */
    public String storageKey() {
        return "tenants/" + tenantId + "/" + path;
    }

    @Override
    public String toString() {
        return storageKey();
    }
}
