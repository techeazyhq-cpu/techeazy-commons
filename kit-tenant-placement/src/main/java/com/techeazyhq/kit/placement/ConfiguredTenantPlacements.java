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

package com.techeazyhq.kit.placement;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Placements from configuration: a default (normally {@code shared}) and the tenants placed elsewhere. Two tenants never share a schema
 * or a database: a configuration that places them so is refused, because each tier past the first is a promise to one tenant.
 */
public final class ConfiguredTenantPlacements implements TenantPlacements {

    private final TenantPlacement fallback;
    private final Map<UUID, TenantPlacement> tenants;

    public ConfiguredTenantPlacements(TenantPlacement fallback, Map<UUID, TenantPlacement> tenants) {
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        if (fallback.tier() != IsolationTier.SHARED) {
            throw new IllegalArgumentException("the default placement is shared: a schema or a database is one tenant's own");
        }
        this.tenants = Map.copyOf(tenants);
        Map<String, UUID> owners = new HashMap<>();
        this.tenants.forEach((tenant, placement) -> {
            if (placement.tier() != IsolationTier.SHARED && owners.putIfAbsent(placement.toString(), tenant) != null) {
                throw new IllegalArgumentException("two tenants are placed in " + placement + ": a schema or a database is one tenant's own");
            }
        });
    }

    /** From text: the default and a map of tenant id to placement, as {@link TenantPlacement#parse} reads them. */
    public static ConfiguredTenantPlacements parse(String fallback, Map<String, String> tenants) {
        Map<UUID, TenantPlacement> placed = new HashMap<>();
        tenants.forEach((tenant, placement) -> placed.put(UUID.fromString(tenant.strip()), TenantPlacement.parse(placement)));
        return new ConfiguredTenantPlacements(fallback == null || fallback.isBlank() ? TenantPlacement.shared()
                : TenantPlacement.parse(fallback), placed);
    }

    @Override
    public TenantPlacement of(UUID tenantId) {
        Objects.requireNonNull(tenantId, "tenantId");
        return tenants.getOrDefault(tenantId, fallback);
    }

    @Override
    public Collection<TenantPlacement> named() {
        return List.copyOf(tenants.values());
    }
}
