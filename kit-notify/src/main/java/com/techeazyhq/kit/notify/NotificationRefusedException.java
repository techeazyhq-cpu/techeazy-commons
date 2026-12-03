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
 * The notification service refused the request: a validation error, an unknown template, a channel the client may not
 * use, no credit, a reused idempotency key, a bad signature. Repeating it would be refused again. The message holds the
 * HTTP status, the service's error code and error id only, never the recipient or the content.
 */
public final class NotificationRefusedException extends RuntimeException {

    private final int status;
    private final String code;
    private final String errorId;

    public NotificationRefusedException(int status, String code, String errorId) {
        super("notification refused: " + status + " " + code + (errorId == null ? "" : " (" + errorId + ")"));
        this.status = status;
        this.code = code;
        this.errorId = errorId;
    }

    /** The HTTP status, such as 400 or 422. */
    public int status() {
        return status;
    }

    /** The service's error code, such as {@code INVALID_REQUEST} or {@code IDEMPOTENCY_KEY_REUSED}. */
    public String code() {
        return code;
    }

    /** The service's error id, such as {@code NS-3009}, or null. */
    public String errorId() {
        return errorId;
    }
}
