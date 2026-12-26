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

package com.techeazyhq.kit.scan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class UploadedFileTest {

    @Test
    void aFileIsOfAnAcceptedTypeWithinTheSizeAndBeginsAsItsTypeDoes() {
        byte[] pdf = "%PDF-1.7 x".getBytes(StandardCharsets.US_ASCII);
        assertEquals(Optional.empty(), UploadedFile.check("application/pdf", pdf, 100));
        assertEquals(Optional.of(UploadedFile.Refusal.TYPE_NOT_ALLOWED), UploadedFile.check("text/html", pdf, 100));
        assertEquals(Optional.of(UploadedFile.Refusal.TYPE_NOT_ALLOWED), UploadedFile.check(null, pdf, 100));
        assertEquals(Optional.of(UploadedFile.Refusal.EMPTY), UploadedFile.check("application/pdf", new byte[0], 100));
        assertEquals(Optional.of(UploadedFile.Refusal.TOO_LARGE), UploadedFile.check("application/pdf", pdf, 4));
        assertEquals(Optional.of(UploadedFile.Refusal.CONTENT_NOT_OF_TYPE), UploadedFile.check("image/png", pdf, 100));
    }
}
