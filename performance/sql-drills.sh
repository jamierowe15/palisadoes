#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
# Database drills against a real PostgreSQL: a missing index, a deadlock, and write skew.
# Uses the ordinary PG* environment variables. Works in its own database, "drills".
set -euo pipefail
cd "$(dirname "$0")/.."
report="${1:-/dev/stdout}"

psql -qXc 'drop database if exists drills' -c 'create database drills' postgres
export PGDATABASE=drills
q() { psql -qXAt -v ON_ERROR_STOP=1 "$@"; }
fail() { echo "FAILED: $*" >&2; exit 1; }

q -f services/ledger-service/src/main/resources/db/migration/V1__ledger.sql
q <<'SQL'
insert into account (id, owner, currency, kind) select 'ACC-' || i, 'Customer ' || i, 'CAD', 'INTERNAL' from generate_series(1, 2000) i;
begin;
insert into journal_entry (reference) select 'seed-' || i from generate_series(1, 200000) i;
alter table posting disable trigger booking_balances;
insert into posting (entry_id, account_id, amount) select i, 'ACC-' || (i % 2000 + 1), 100 from generate_series(1, 200000) i;
insert into posting (entry_id, account_id, amount) select i, 'CASH-DESK', -100 from generate_series(1, 200000) i;
alter table posting enable trigger booking_balances;
commit;
analyze;
SQL

# 1. Missing index
statement="select * from posting where account_id = 'ACC-77' order by id desc limit 20"
measure() {
  q -c "explain (analyze, buffers, format json) $statement" | python3 -c '
import json, sys
plan = json.load(sys.stdin)[0]
node = plan["Plan"]
print(node["Shared Hit Blocks"] + node["Shared Read Blocks"], round(plan["Execution Time"], 2))'
}
q -c "set max_parallel_workers_per_gather = 0" >/dev/null
read -r pages_before ms_before <<<"$(measure)"
q -f services/ledger-service/src/main/resources/db/migration/V2__statement_index.sql
q -c analyze
read -r pages_after ms_after <<<"$(measure)"
(( pages_after * 10 < pages_before )) || fail "index did not help: $pages_before -> $pages_after pages"

# 2. Deadlock: two transfers lock the same accounts in opposite order, then in one agreed order
# Only errors are wanted, not output, so the order of the redirects is on purpose.
# shellcheck disable=SC2069
transfer() { q -c "begin; update account set balance = balance - 1 where id = '$1'; select pg_sleep(1); update account set balance = balance + 1 where id = '$2'; commit" 2>&1 >/dev/null || true; }
opposite="$(transfer ACC-1 ACC-2 & transfer ACC-2 ACC-1 & wait)"
grep -q 'deadlock detected' <<<"$opposite" || fail "expected a deadlock"
ordered="$(transfer ACC-1 ACC-2 & transfer ACC-1 ACC-2 & wait)"
[[ -z "$ordered" ]] || fail "ordered locking still failed: $ordered"

# 3. Write skew: two withdrawals each see enough shared money, and together overdraw it
skew() {
  q -c "update account set balance = 100 where id in ('ACC-1', 'ACC-2')"
  withdraw() { q -c "begin isolation level $1; select sum(balance) from account where id in ('ACC-1', 'ACC-2'); select pg_sleep(1); update account set balance = balance - 150 where id = '$2'; commit" >/dev/null 2>&1 || true; }
  withdraw "$1" ACC-1 & withdraw "$1" ACC-2 & wait
  q -c "select sum(balance) from account where id in ('ACC-1', 'ACC-2')"
}
repeatable="$(skew 'repeatable read')"
serializable="$(skew serializable)"
[[ "$repeatable" == -100 && "$serializable" == 50 ]] || fail "write skew: got $repeatable and $serializable"

# 4. The database itself refuses an unbalanced booking
if q -c "begin; insert into journal_entry (reference) values ('bad'); insert into posting (entry_id, account_id, amount) select max(id), 'ACC-1', 5 from journal_entry; commit" 2>/dev/null; then
  fail "an unbalanced booking was accepted"
fi

cat > "$report" <<MD
| Drill | Before | After | Cause |
|---|---:|---:|---|
| ✅ Missing index | $pages_before pages, $ms_before ms | $pages_after pages, $ms_after ms | The statement query read the whole posting table |
| ✅ Deadlock | 1 transfer killed | 0 | Accounts were locked in different orders |
| ✅ Write skew | balance $repeatable | balance $serializable | Repeatable read lets two decisions miss each other; serializable stops one |
| ✅ Unbalanced booking | - | refused | A deferred trigger checks every booking at commit |
MD
