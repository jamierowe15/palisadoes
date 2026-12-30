-- SPDX-FileCopyrightText: 2026 Jamie Rowe
-- SPDX-License-Identifier: MIT
create table chain_tx (
    ref         text primary key,
    kind        text   not null check (kind in ('MINT', 'BURN')),
    payment_ref text   not null,
    wallet      text   not null,
    amount      bigint not null check (amount > 0),
    nonce       bigint not null unique,
    raw         text   not null,
    hash        text   not null,
    tip         numeric not null,
    max_fee     numeric not null,
    status      text   not null check (status in ('PENDING', 'FINAL', 'FAILED')),
    -- What to tell the ledger when a redemption finishes. Empty for mints.
    account     text,
    sent_at     timestamptz not null default now()
);
create index chain_tx_pending on chain_tx (nonce) where status = 'PENDING';

-- Every hash a transaction ever had. After a fee bump, the older version may still be the one that is mined.
create table chain_tx_hash (
    hash text primary key,
    ref  text not null references chain_tx (ref)
);

create table chain_block (
    number bigint primary key,
    hash   text not null
);

create table chain_event (
    block_number bigint not null references chain_block (number) on delete cascade,
    log_index    bigint not null,
    kind         text   not null,
    ref          text   not null,
    wallet       text   not null,
    amount       bigint not null,
    primary key (block_number, log_index)
);

create table outbox (
    id           uuid primary key,
    topic        text not null,
    message_key  text not null,
    type         text not null,
    payload      text not null,
    seq          bigint generated always as identity,
    published_at timestamptz
);
create index outbox_waiting on outbox (seq) where published_at is null;

create table inbox (
    message_id  text primary key,
    received_at timestamptz not null default now()
);
