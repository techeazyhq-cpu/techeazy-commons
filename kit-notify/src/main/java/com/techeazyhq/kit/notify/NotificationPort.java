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

import reactor.core.publisher.Mono;

/**
 * The one boundary a product's services call to send a notification. An accepted send is stored durably by the
 * notification service and delivered in the background, at least once.
 *
 * <p>Answers: a {@link NotificationReceipt} when accepted (or when the same {@link Notification#idempotencyKey()} was
 * accepted before: nothing is sent twice); {@link NotificationRefusedException} when the service refused the request
 * (repeating it would be refused again); {@link NotificationUnavailableException} when it could not be reached or kept
 * failing after the allowed retries (try later with the same idempotency key).
 */
public interface NotificationPort {

    Mono<NotificationReceipt> send(Notification notification);
}
