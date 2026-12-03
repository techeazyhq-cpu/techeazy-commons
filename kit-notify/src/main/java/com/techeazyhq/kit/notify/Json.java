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

import java.util.Map;

/**
 * Writes the request body once, as exact bytes, because the signature covers those bytes: re-serialising after signing
 * would change them. Only what {@link Notification#fields()} holds: strings, integers and string maps.
 */
final class Json {

    private static final char BACKSLASH = 92;

    private Json() {
    }

    static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        if (value instanceof String s) {
            string(s, out);
        } else if (value instanceof Integer || value instanceof Long || value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                string(String.valueOf(e.getKey()), out);
                out.append(':');
                write(e.getValue(), out);
            }
            out.append('}');
        } else {
            throw new IllegalArgumentException("not a JSON value of a notification: " + (value == null ? "null" : value.getClass()));
        }
    }

    private static void string(String s, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // character codes, not escape sequences: quote 34, backslash 92, then the short escapes JSON defines
            switch (c) {
                case 34 -> out.append(BACKSLASH).append('"');
                case 92 -> out.append(BACKSLASH).append(BACKSLASH);
                case 10 -> out.append(BACKSLASH).append('n');
                case 13 -> out.append(BACKSLASH).append('r');
                case 9 -> out.append(BACKSLASH).append('t');
                case 8 -> out.append(BACKSLASH).append('b');
                case 12 -> out.append(BACKSLASH).append('f');
                default -> {
                    // other control characters, and the two line separators JavaScript does not accept in a string
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        out.append(BACKSLASH).append('u').append(String.format("%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
