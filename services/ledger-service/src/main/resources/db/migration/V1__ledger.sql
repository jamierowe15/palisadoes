-- SPDX-FileCopyrightText: 2026 Jamie Rowe
-- SPDX-License-Identifier: MIT
create table account (
    id        text primary key,
    owner     text   not null,
    currency  varchar(3) not null,
    wallet    text,
    kind      text   not null check (kind in ('CUSTOMER', 'INTERNAL')),
    is_open   boolean not null default true,
    balance   bigint not null default 0,
    version   bigint not null default 0,
    -- The database refuses an overdraft even if the application has a bug.
    constraint customer_never_negative check (kind = 'INTERNAL' or balance >= 0)
);

create table journal_entry (
    id         bigint generated always as identity primary key,
    reference  text not null unique,
    created_at timestamptz not null default now()
);

create table posting (
    id         bigint generated always as identity primary key,
    entry_id   bigint not null references journal_entry (id),
    account_id text   not null references account (id),
    amount     bigint not null check (amount <> 0)
);

-- The last check on double entry: at commit, each booking must add up to zero.
create function booking_must_balance() returns trigger language plpgsql as $$
begin
    if (select sum(amount) from posting where entry_id = new.entry_id) <> 0 then
        raise exception 'Booking % does not balance', new.entry_id;
    end if;
    return null;
end $$;

create constraint trigger booking_balances after insert on posting
    deferrable initially deferred for each row execute function booking_must_balance();

create table redemption (
    id         text primary key,
    account_id text   not null references account (id),
    amount     bigint not null check (amount > 0),
    status     text   not null check (status in ('REQUESTED', 'PAID', 'BURN_FAILED', 'CREDIT_FAILED'))
);

create table audit_line (
    seq           bigint generated always as identity primary key,
    at            timestamptz not null,
    actor         text not null,
    action        text not null,
    previous_hash char(64) not null,
    hash          char(64) not null unique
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

insert into account (id, owner, currency, kind) values
    ('TOKENS-IN-TRANSIT', 'Bank', 'CAD', 'INTERNAL'),
    ('TOKENS-ISSUED', 'Bank', 'CAD', 'INTERNAL'),
    ('CASH-DESK', 'Bank', 'CAD', 'INTERNAL');
