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

package com.techeazyhq.kit.test.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A setting that decides what a connection may see (the tenant, a scope) is set for the <b>transaction</b>, never for the session:
 * {@code set_config(name, value, true)}, or {@code SET LOCAL}. A session-level setting stays on the connection when the pool hands it to
 * the next request, which then runs as the previous request's tenant. This rule finds, in the main sources, every {@code set_config}
 * whose third argument is not the literal {@code true}, and every {@code SET} of a custom setting that is not {@code SET LOCAL}.
 */
public final class SessionSettingRule {

    private static final Pattern SET_CONFIG = Pattern.compile("set_config\\s*\\(([^()]*(?:\\([^()]*\\)[^()]*)*)\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SESSION_SET = Pattern.compile("\\bSET\\s+(?!LOCAL\\b)(?:SESSION\\s+)?([a-z_]+\\.[a-z_]+)\\b",
            Pattern.CASE_INSENSITIVE);

    private SessionSettingRule() {
    }

    /** The places, as {@code file:line}, that set a setting for the session. Looks at {@code .java} and {@code .sql} under the roots. */
    public static List<String> violations(Path... roots) {
        List<String> found = new ArrayList<>();
        for (Path root : roots) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java") || f.toString().endsWith(".sql")).sorted().toList()) {
                    scan(file, found);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return found;
    }

    private static void scan(Path file, List<String> found) throws IOException {
        String text = Files.readString(file);
        Matcher call = SET_CONFIG.matcher(text);
        while (call.find()) {
            String[] args = call.group(1).split(",");
            if (args.length != 3 || !args[2].strip().equalsIgnoreCase("true")) {
                found.add(file + ":" + line(text, call.start()) + " set_config without true (a session-level setting)");
            }
        }
        Matcher set = SESSION_SET.matcher(text);
        while (set.find()) {
            found.add(file + ":" + line(text, set.start()) + " SET " + set.group(1) + " without LOCAL (a session-level setting)");
        }
    }

    private static int line(String text, int index) {
        return (int) text.substring(0, index).chars().filter(c -> c == '\n').count() + 1;
    }
}
