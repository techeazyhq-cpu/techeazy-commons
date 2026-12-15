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
# The token of a service that registers secrets (a tenant's credentials made at onboarding): it writes and destroys, and cannot read a value (it may ask whether a secret exists: the metadata holds no value).
# {{mount}} stands for the KV version 2 mount.
path "{{mount}}/data/*" {
  capabilities = ["create", "update"]
}
path "{{mount}}/metadata/*" {
  capabilities = ["read", "delete"]
}
