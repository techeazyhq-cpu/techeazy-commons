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


package com.techeazyhq.kit.test.fixture.waiver.app;

import com.techeazyhq.kit.test.fixture.waiver.dom.SiteStore;
import com.techeazyhq.kit.test.fixture.waiver.dom.StaffStore;

public final class ReadStaff {
    private final StaffStore store;
    private final SiteStore sites;
    private final AccessCheck access;

    public ReadStaff(StaffStore store, SiteStore sites, AccessCheck access) {
        this.store = store;
        this.sites = sites;
        this.access = access;
    }
}
