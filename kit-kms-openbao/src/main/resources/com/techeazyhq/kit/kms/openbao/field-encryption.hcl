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
# The rights of a service that seals and opens fields (kit-fieldcrypt's KeyEncryptionKeys over OpenBaoTransitKeys): encrypt,
# decrypt, rewrap and the blind-index HMAC with existing keys, and reading a key's versions. Never create: OpenBao's encrypt creates a
# missing key for a token that may, which would silently give a destroyed (crypto-shredded) tenant a new key. Never rotate, retire or
# delete: that is the key administration policy, for the key service only. The mount is {{mount}}.
path "{{mount}}/encrypt/*" {
  capabilities = ["update"]
}
path "{{mount}}/decrypt/*" {
  capabilities = ["update"]
}
path "{{mount}}/rewrap/*" {
  capabilities = ["update"]
}
path "{{mount}}/hmac/*" {
  capabilities = ["update"]
}
path "{{mount}}/keys/*" {
  capabilities = ["read"]
}
