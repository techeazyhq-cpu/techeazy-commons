#!/bin/sh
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
# Creates every database and role in databases.conf that is missing, as the superuser. Never drops or changes what exists,
# so it runs on every start. Each database is closed to PUBLIC: a product's roles reach its own database only.
set -eu
CONF=${CONF:-/common/databases.conf}
grep -v '^[[:space:]]*#' "$CONF" | grep -v '^[[:space:]]*$' | while read -r db owner owner_pw app app_pw defaults; do
  roles="\"$owner\""
  [ "$app" = "-" ] || roles="$roles, \"$app\""
  psql -v ON_ERROR_STOP=1 -q -d postgres <<SQL
DO \$\$ BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$owner') THEN CREATE ROLE "$owner" LOGIN PASSWORD '$owner_pw'; END IF;
END \$\$;
SQL
  if [ "$app" != "-" ]; then
    psql -v ON_ERROR_STOP=1 -q -d postgres <<SQL
DO \$\$ BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$app') THEN
    CREATE ROLE "$app" LOGIN PASSWORD '$app_pw' NOSUPERUSER NOCREATEDB NOCREATEROLE;
  END IF;
END \$\$;
SQL
  fi
  psql -v ON_ERROR_STOP=1 -q -d postgres <<SQL
SELECT format('CREATE DATABASE %I OWNER %I', '$db', '$owner') WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '$db')\gexec
REVOKE ALL ON DATABASE "$db" FROM PUBLIC;
GRANT CONNECT ON DATABASE "$db" TO $roles;
SQL
  psql -v ON_ERROR_STOP=1 -q -d "$db" <<SQL
ALTER SCHEMA public OWNER TO "$owner";
SQL
  if [ "$app" != "-" ] && [ "$defaults" = "yes" ]; then
    psql -v ON_ERROR_STOP=1 -q -d "$db" <<SQL
GRANT USAGE ON SCHEMA public TO "$app";
ALTER DEFAULT PRIVILEGES FOR ROLE "$owner" IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO "$app";
ALTER DEFAULT PRIVILEGES FOR ROLE "$owner" IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO "$app";
SQL
  fi
  if [ "$app" = "-" ]; then echo "database $db: owner $owner"; else echo "database $db: owner $owner, app $app"; fi
done
