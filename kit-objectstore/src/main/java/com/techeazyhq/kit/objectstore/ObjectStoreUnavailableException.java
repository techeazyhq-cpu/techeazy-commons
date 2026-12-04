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

package com.techeazyhq.kit.objectstore;

/**
 * The store could not be reached, was too slow, or failed (a 5xx). Safe to try again later with the same key and content: a write
 * that did get through is answered as such, never stored twice.
 */
public final class ObjectStoreUnavailableException extends RuntimeException {

    public ObjectStoreUnavailableException(String reason, Throwable cause) {
        super("object store unavailable: " + reason, cause);
    }
}
