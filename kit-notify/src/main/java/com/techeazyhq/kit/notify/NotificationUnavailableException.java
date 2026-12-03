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

/**
 * The notification service could not take the request now: unreachable, too slow, overloaded (429) or failing (5xx),
 * after the allowed retries. Safe to try again later with the same idempotency key: a send that did get through is not
 * sent twice.
 */
public final class NotificationUnavailableException extends RuntimeException {

    public NotificationUnavailableException(String reason, Throwable cause) {
        super("notification service unavailable: " + reason, cause);
    }
}
