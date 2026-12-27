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

package com.techeazyhq.kit.detect.web;

import com.techeazyhq.kit.detect.Finding;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rule that refuses a client a detector advised to block, for a time. It is in memory and per instance: with N instances a client
 * is refused by those that saw enough of it.
 */
public final class BlockList implements InlineRule {

    private record Block(Finding finding, Instant until) {
    }

    private final Duration duration;
    private final Map<String, Block> blocked = new ConcurrentHashMap<>();

    public BlockList(Duration duration) {
        this.duration = Objects.requireNonNull(duration, "duration");
    }

    public void block(Finding finding) {
        blocked.put(finding.tenantRef() + "|" + finding.subjectRef(), new Block(finding, finding.at().plus(duration)));
    }

    public Duration duration() {
        return duration;
    }

    @Override
    public Optional<Finding> check(Request request) {
        String key = request.tenantRef() + "|" + request.clientRef();
        Block block = blocked.get(key);
        if (block == null) {
            return Optional.empty();
        }
        if (!request.at().isBefore(block.until())) {
            blocked.remove(key, block);
            return Optional.empty();
        }
        return Optional.of(block.finding());
    }
}
