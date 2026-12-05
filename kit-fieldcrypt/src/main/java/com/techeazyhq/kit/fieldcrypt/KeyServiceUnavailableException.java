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


package com.techeazyhq.kit.fieldcrypt;

/**
 * The key store could not be reached or did not answer in time. Nothing is known about the value: it is neither tampered with nor
 * erased, so a caller tries again later and never treats it as {@link FieldDecryptionException} or {@link KeyDestroyedException}.
 * Carries no detail of the key store's answer.
 */
public final class KeyServiceUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public KeyServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
