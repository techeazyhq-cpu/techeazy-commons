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

package com.techeazyhq.kit.retention;

/** The legal-hold register cannot answer, so it cannot be known that nothing is held: the erasure does not happen. */
public class LegalHoldsUnavailableException extends RuntimeException {

    public LegalHoldsUnavailableException(String message) {
        super(message);
    }

    public LegalHoldsUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
