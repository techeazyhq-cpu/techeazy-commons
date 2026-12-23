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


package com.techeazyhq.kit.detect;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AD-12, before a message is sent: personal identifiers in its text, a send to someone who opted out, and far more messages than usual.
 * The patterns catch identifiers with a known shape only (e-mail, Indian mobile, Aadhaar, ABHA, PAN); they cannot find a name or a
 * diagnosis written in words, which templates must not allow in the first place. The finding never repeats the text.
 */
public final class NotificationCheck {

    private static final List<Pattern> IDENTIFIERS = List.of(
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"),
            Pattern.compile("(?<!\\d)(\\+91[ -]?)?[6-9]\\d{9}(?!\\d)"),
            Pattern.compile("(?<!\\d)\\d{4}[ -]?\\d{4}[ -]?\\d{4}(?!\\d)"),
            Pattern.compile("(?<!\\d)\\d{2}-\\d{4}-\\d{4}-\\d{4}(?!\\d)"),
            Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b"));

    public List<Finding> check(String tenantRef, String templateRef, String text, boolean optedOut, long sentThisHour, long usualPerHour,
            Instant at) {
        List<Finding> found = new ArrayList<>();
        if (IDENTIFIERS.stream().anyMatch(p -> p.matcher(text).find())) {
            found.add(new Finding("AD-12", "identifier-in-message", tenantRef, templateRef, Finding.Advice.BLOCK, at));
        }
        if (optedOut) {
            found.add(new Finding("AD-12", "opted-out", tenantRef, templateRef, Finding.Advice.BLOCK, at));
        }
        if (usualPerHour > 0 && sentThisHour > usualPerHour * 5) {
            found.add(new Finding("AD-12", "abnormal-volume", tenantRef, templateRef, Finding.Advice.ALERT, at));
        }
        return found;
    }
}
