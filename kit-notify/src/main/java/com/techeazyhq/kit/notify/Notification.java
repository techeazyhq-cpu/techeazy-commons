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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One notification to one recipient, checked against the notification service's rules before it leaves the product, so a
 * mistake is found in the product's own tests and not as a refused request.
 *
 * <ul>
 *   <li>Either a {@code templateName} (with its {@code variables}) or the text itself ({@code body}, and a {@code subject}
 *       for e-mail), never both.</li>
 *   <li>An {@code idempotencyKey} always: the same key for every retry of the same send (from the command, the saga step or
 *       the event that caused it), a new one for every distinct send. The service sends a key's message once.</li>
 *   <li>{@code data} on a push only: at most 10 string pairs, an id for the app to open, never personal data.</li>
 *   <li>{@code validitySeconds} on an {@link Category#OTP} only, 60 to 900.</li>
 * </ul>
 *
 * <p>{@link #toString()} names the channel, template and key only: the recipient, the variables, the text and the data are
 * personal or confidential and must never reach a log.
 */
public record Notification(Channel channel, String recipient, String templateName, Map<String, String> variables,
        String subject, String body, Category category, Integer validitySeconds, String clientReference, String from,
        Map<String, String> data, String idempotencyKey) {

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9._:-]{1,128}");
    private static final Pattern DATA_KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,39}");
    private static final Set<String> RESERVED_DATA = Set.of("messageId", "from", "message_type", "collapse_key", "notification");

    public Notification {
        Objects.requireNonNull(channel, "channel");
        require(recipient != null && !recipient.isBlank(), "a recipient is required");
        require(idempotencyKey != null && KEY.matcher(idempotencyKey).matches(),
                "an idempotency key is required: 1 to 128 letters, digits, '.', '_', ':' or '-'");
        boolean template = templateName != null && !templateName.isBlank();
        boolean text = body != null && !body.isBlank();
        require(template != text, "give a templateName or a body, not both and not neither");
        require(text || subject == null, "a template has its own subject");
        require(!text || channel != Channel.EMAIL || (subject != null && !subject.isBlank()), "an e-mail needs a subject");
        require(from == null || channel == Channel.EMAIL, "from is for e-mail only");
        require(clientReference == null || (!clientReference.isBlank() && clientReference.length() <= 120),
                "clientReference is 1 to 120 characters");
        require(validitySeconds == null || (category == Category.OTP && validitySeconds >= 60 && validitySeconds <= 900),
                "validitySeconds is for an OTP only, 60 to 900");
        variables = Map.copyOf(variables == null ? Map.of() : variables);
        data = data == null ? Map.of() : Map.copyOf(data);
        require(data.isEmpty() || channel == Channel.PUSH, "data is for a push only");
        require(data.size() <= 10, "at most 10 data pairs");
        for (Map.Entry<String, String> e : data.entrySet()) {
            require(DATA_KEY.matcher(e.getKey()).matches() && !RESERVED_DATA.contains(e.getKey()),
                    "a data key is 1 to 40 letters, digits or '_', starts with a letter, and is not reserved");
            require(e.getValue() != null && e.getValue().length() <= 256, "a data value is a string of up to 256 characters");
        }
    }

    /** A send from a template: the usual way, so the text is reviewed once and not built in code. */
    public static Notification template(Channel channel, String recipient, String templateName, Map<String, String> variables,
            String idempotencyKey) {
        return new Notification(channel, recipient, templateName, variables, null, null, null, null, null, null, null,
                idempotencyKey);
    }

    public Notification withCategory(Category value) {
        return new Notification(channel, recipient, templateName, variables, subject, body, value, validitySeconds,
                clientReference, from, data, idempotencyKey);
    }

    public Notification withValiditySeconds(int value) {
        return new Notification(channel, recipient, templateName, variables, subject, body, category, value,
                clientReference, from, data, idempotencyKey);
    }

    public Notification withClientReference(String value) {
        return new Notification(channel, recipient, templateName, variables, subject, body, category, validitySeconds,
                value, from, data, idempotencyKey);
    }

    public Notification withData(Map<String, String> value) {
        return new Notification(channel, recipient, templateName, variables, subject, body, category, validitySeconds,
                clientReference, from, value, idempotencyKey);
    }

    /** The JSON fields of the client API's {@code POST /v1/notifications}, in a fixed order, absent values left out. */
    Map<String, Object> fields() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("channel", channel.name());
        f.put("recipient", recipient);
        put(f, "templateName", templateName);
        if (!variables.isEmpty()) {
            f.put("variables", new java.util.TreeMap<>(variables));
        }
        put(f, "subject", subject);
        put(f, "body", body);
        put(f, "category", category == null ? null : category.name());
        put(f, "validitySeconds", validitySeconds);
        put(f, "clientReference", clientReference);
        put(f, "from", from);
        if (!data.isEmpty()) {
            f.put("data", new java.util.TreeMap<>(data));
        }
        return f;
    }

    @Override
    public String toString() {
        return "Notification[channel=" + channel + ", template=" + templateName + ", category=" + category
                + ", idempotencyKey=" + idempotencyKey + "]";
    }

    private static void put(Map<String, Object> f, String name, Object value) {
        if (value != null) {
            f.put(name, value);
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }
}
