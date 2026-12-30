-- SPDX-FileCopyrightText: 2026 Jamie Rowe
-- SPDX-License-Identifier: MIT
-- Found by performance/sql-drills.sh: an account statement read the whole posting table.
create index posting_by_account on posting (account_id, id desc);
