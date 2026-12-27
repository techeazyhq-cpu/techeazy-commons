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
import com.techeazyhq.kit.detect.NotificationCheck;
import com.techeazyhq.kit.notify.Notification;
import com.techeazyhq.kit.notify.NotificationPort;
import com.techeazyhq.kit.notify.NotificationReceipt;
import com.techeazyhq.kit.notify.NotificationRefusedException;
import com.techeazyhq.kit.requestcontext.RequestContext;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import reactor.core.publisher.Mono;

/**
 * AD-12 before a message leaves: one whose words hold what looks like an identifier (an e-mail address, a phone, Aadhaar, ABHA or PAN
 * number) is not sent, and a signal is raised. The words checked are the subject, the body and the variables, except {@code link}.
 */
public final class NotificationWatch implements NotificationPort {

    private final NotificationPort delegate;
    private final DetectionRuntime runtime;
    private final Clock clock;
    private final NotificationCheck check = new NotificationCheck();

    public NotificationWatch(NotificationPort delegate, DetectionRuntime runtime, Clock clock) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Mono<NotificationReceipt> send(Notification n) {
        return RequestContext.current().map(c -> String.valueOf(c.claims().tenantId()))
                .onErrorReturn("platform")
                .flatMap(tenant -> {
                    String words = n.variables().entrySet().stream().filter(e -> !e.getKey().equals("link")).map(Map.Entry::getValue)
                            .collect(Collectors.joining(" ")) + " " + Objects.toString(n.subject(), "") + " "
                            + Objects.toString(n.body(), "");
                    String template = n.templateName() == null ? "free-text" : n.templateName();
                    List<Finding> found = check.check(tenant, template, words, false, 0, 0, clock.instant());
                    return found.isEmpty() ? delegate.send(n)
                            : runtime.raise(found).then(Mono.error(
                                    new NotificationRefusedException(422, "notification-identifier-blocked", null)));
                });
    }
}
