# Copyright 2026 Vasantha Kumar
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
# @author Vasantha Kumar <vasantha.kumar@hotmail.com>
#
# The rights of the key service (kit-fieldcrypt's KeyAdministration over OpenBaoTransitKeys): create a tenant's keys, rotate them,
# retire old versions (config: min_decryption_version), and destroy them (config: deletion_allowed, then delete). It cannot encrypt or
# decrypt anything: holding this token gives no access to any tenant's data. The mount is {{mount}}.
path "{{mount}}/keys/*" {
  capabilities = ["create", "update", "read", "delete"]
}
path "{{mount}}/keys/+/rotate" {
  capabilities = ["update"]
}
path "{{mount}}/keys/+/config" {
  capabilities = ["update"]
}
