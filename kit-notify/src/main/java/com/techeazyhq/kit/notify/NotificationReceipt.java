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

package com.techeazyhq.kit.notify;

import java.util.List;
import java.util.Objects;

/**
 * An accepted send: the service's request id, its message ids, and whether this answer is a replay of an earlier send
 * with the same idempotency key (then nothing was sent again).
 */
public record NotificationReceipt(String requestId, List<String> messageIds, boolean idempotentReplay) {

    public NotificationReceipt {
        Objects.requireNonNull(requestId, "requestId");
        messageIds = List.copyOf(messageIds == null ? List.of() : messageIds);
    }
}
