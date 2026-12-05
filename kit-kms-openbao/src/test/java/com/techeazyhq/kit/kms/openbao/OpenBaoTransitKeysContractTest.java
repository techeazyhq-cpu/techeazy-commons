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


package com.techeazyhq.kit.kms.openbao;

import com.techeazyhq.kit.fieldcrypt.KeyAdministration;
import com.techeazyhq.kit.fieldcrypt.KeyEncryptionKeys;
import com.techeazyhq.kit.fieldcrypt.KeyEncryptionKeysContract;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;

/**
 * OpenBao's Transit engine passes the contract every key store passes, each side with only its own policy: a service seals and opens
 * with the field encryption token, the key service creates, rotates, retires and destroys with the key administration token.
 */
class OpenBaoTransitKeysContractTest extends KeyEncryptionKeysContract {

    private static OpenBaoTransitKeys sealing;
    private static OpenBaoTransitKeys administering;

    @BeforeAll
    static void start() {
        OpenBaoServer.start();
        sealing = new OpenBaoTransitKeys(OpenBaoServer.address(), OpenBaoServer.MOUNT, OpenBaoServer::sealingToken, Duration.ofSeconds(10));
        administering = new OpenBaoTransitKeys(OpenBaoServer.address(), OpenBaoServer.MOUNT, OpenBaoServer::administrationToken,
                Duration.ofSeconds(10));
    }

    @Override
    protected KeyEncryptionKeys keys() {
        return sealing;
    }

    @Override
    protected KeyAdministration administration() {
        return administering;
    }
}
