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

package com.techeazyhq.kit.test;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaEnumConstant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * "No handler reaches guarded data without the guards." A port marked {@code @GuardedData} (techeazy-commons, kit-dom) reaches data
 * that needs the access policy, and, when it is class D3 or D4, the consent check. Any class in the application or interface
 * layer that depends on such a port must also depend on the access guard, and for D3 and D4 on the consent guard. The adapters
 * (infrastructure), the composition root (boot) and the port itself are not checked: they implement the port or wire it.
 *
 * <p><b>Waivers.</b> A D3 or D4 port that declares a legal basis other than consent ({@code basis = EMPLOYMENT}, say) does not need
 * the consent guard; it still needs the access guard. Because that leaves personal data unchecked against consent, every such port
 * must be named in the service's reviewed list (the waivers the Architecture &amp; Compliance Office recorded), and the list must name
 * nothing else: a new waiver, or one whose port changed, fails the build until the list is changed in a reviewed pull request.
 *
 * <p><b>System processes.</b> A class of the application layer that runs with no caller (a saga's steps, a scheduled job) carries
 * out what a use case already decided under the access guard: there is no one to ask the access policy about. It may reach guarded
 * data without the access guard only when it is named in the service's reviewed list of system processes, and the list must name
 * nothing else: a class of the application layer that reaches guarded data. The consent guard is still needed for D3 and D4 data
 * processed on consent: a process does not consent for anyone. An interface class always has a caller, so it can never be one.
 *
 * <p>The annotation and the guards are named by class name, so this library depends on neither.
 */
public final class GuardedDataRule {

    static final String ANNOTATION = "com.techeazyhq.kit.dom.GuardedData";
    private static final Set<String> NEEDS_CONSENT = Set.of("D3", "D4");
    private static final String CONSENT = "CONSENT";

    private GuardedDataRule() {
    }

    /** The violations, for a service that records no waiver. */
    public static List<String> violations(JavaClasses classes, String basePackage, String accessGuard, String consentGuard) {
        return violations(classes, basePackage, accessGuard, consentGuard, Set.of());
    }

    /**
     * The violations, one line each. {@code consentGuard} may be null for a service with no D3 or D4 port processed on consent; if
     * there is one, it is a violation that none is named. {@code reviewedWaivers} are the class names of the ports whose waiver of
     * the consent check was reviewed.
     */
    public static List<String> violations(JavaClasses classes, String basePackage, String accessGuard, String consentGuard,
            Set<String> reviewedWaivers) {
        return violations(classes, basePackage, accessGuard, consentGuard, reviewedWaivers, Set.of());
    }

    /**
     * The violations, as above, for a service that also runs {@code reviewedSystemProcesses}: the class names of the application
     * layer's classes that run with no caller, reviewed, which need no access guard.
     */
    public static List<String> violations(JavaClasses classes, String basePackage, String accessGuard, String consentGuard,
            Set<String> reviewedWaivers, Set<String> reviewedSystemProcesses) {
        List<String> found = new ArrayList<>();
        Set<String> processesReaching = new TreeSet<>();
        for (JavaClass user : classes) {
            if (!(inLayer(user, basePackage, "app") || inLayer(user, basePackage, "ifc")) || user.isAnnotatedWith(ANNOTATION)) {
                continue;
            }
            Set<String> uses = user.getDirectDependenciesFromSelf().stream().map(Dependency::getTargetClass)
                    .map(JavaClass::getName).collect(Collectors.toSet());
            Set<String> missing = new TreeSet<>();
            for (JavaClass guarded : classes) {
                if (!guarded.isAnnotatedWith(ANNOTATION) || !uses.contains(guarded.getName())) {
                    continue;
                }
                String classification = classification(guarded);
                boolean process = inLayer(user, basePackage, "app") && reviewedSystemProcesses.contains(user.getName());
                if (process) {
                    processesReaching.add(user.getName());
                } else if (accessGuard == null || !uses.contains(accessGuard)) {
                    missing.add("the access guard " + accessGuard);
                }
                if (NEEDS_CONSENT.contains(classification) && CONSENT.equals(basis(guarded))
                        && (consentGuard == null || !uses.contains(consentGuard))) {
                    missing.add("the consent guard " + consentGuard + " (the data is " + classification + ")");
                }
            }
            if (!missing.isEmpty()) {
                found.add(user.getName() + " reaches guarded data and does not use " + String.join(" and ", missing));
            }
        }
        for (String reviewed : new TreeSet<>(reviewedSystemProcesses)) {
            if (!processesReaching.contains(reviewed)) {
                found.add(reviewed + " is on the reviewed list of system processes but is not a class of the application layer that"
                        + " reaches guarded data");
            }
        }
        Map<String, String> waivers = waivers(classes);
        for (Map.Entry<String, String> waiver : waivers.entrySet()) {
            if (!reviewedWaivers.contains(waiver.getKey())) {
                found.add(waiver.getKey() + " waives the consent check (" + waiver.getValue()
                        + ") and is not on the service's reviewed list of waivers");
            }
        }
        for (String reviewed : new TreeSet<>(reviewedWaivers)) {
            if (!waivers.containsKey(reviewed)) {
                found.add(reviewed + " is on the reviewed list of waivers but is not a D3 or D4 port with a basis other than consent");
            }
        }
        return found;
    }

    /**
     * The ports that waive the consent check: each D3 or D4 port with a basis other than consent, by class name, with its class and
     * basis ("D3, EMPLOYMENT"). The list the Architecture &amp; Compliance Office reviews.
     */
    public static Map<String, String> waivers(JavaClasses classes) {
        Map<String, String> waivers = new TreeMap<>();
        for (JavaClass guarded : classes) {
            if (guarded.isAnnotatedWith(ANNOTATION) && NEEDS_CONSENT.contains(classification(guarded))
                    && !CONSENT.equals(basis(guarded))) {
                waivers.put(guarded.getName(), classification(guarded) + ", " + basis(guarded));
            }
        }
        return waivers;
    }

    private static String classification(JavaClass guarded) {
        return guarded.getAnnotationOfType(ANNOTATION).get("classification").map(Object::toString).orElse("");
    }

    /** The declared basis, by name; consent when none is declared. */
    private static String basis(JavaClass guarded) {
        return guarded.getAnnotationOfType(ANNOTATION).get("basis")
                .map(value -> value instanceof JavaEnumConstant constant ? constant.name() : value.toString()).orElse(CONSENT);
    }

    private static boolean inLayer(JavaClass type, String basePackage, String layer) {
        return type.getPackageName().startsWith(basePackage + "." + layer);
    }
}
