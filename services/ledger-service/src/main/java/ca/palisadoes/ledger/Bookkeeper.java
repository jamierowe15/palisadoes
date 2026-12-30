// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.core.JournalEntry;
import ca.palisadoes.core.JournalEntry.Posting;
import ca.palisadoes.starter.ErrorResponses.Refused;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The only class that changes balances. */
@Component
class Bookkeeper {

    private final AccountRepository accounts;
    private final JdbcClient jdbc;

    Bookkeeper(AccountRepository accounts, JdbcClient jdbc) {
        this.accounts = accounts;
        this.jdbc = jdbc;
    }

    /**
     * Books an entry once. Sending the same reference again changes nothing and returns false. Sending it with
     * different contents is refused, because one of the two callers must be wrong.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean book(JournalEntry entry) {
        // A second caller with this reference waits here until the first commits, then sees the conflict.
        var newId = jdbc.sql("insert into journal_entry (reference) values (?) on conflict do nothing returning id")
                .param(entry.reference()).query(Long.class).optional();
        if (newId.isEmpty()) {
            requireSame(entry);
            return false;
        }
        var locked = accounts.lockAll(entry.postings().stream().map(Posting::account).distinct().toList()).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        for (Posting posting : entry.postings()) {
            Account account = locked.get(posting.account());
            if (account == null) {
                throw new Refused(HttpStatus.NOT_FOUND, "No account " + posting.account());
            }
            if (!account.isOpen()) {
                throw new Refused(HttpStatus.CONFLICT, "Account " + account.getId() + " is closed");
            }
            if (!account.getCurrency().equals(posting.amount().currency())) {
                throw new Refused(HttpStatus.UNPROCESSABLE_ENTITY, "Account " + account.getId() + " holds " + account.getCurrency());
            }
            account.add(posting.amount().minor());
            if (account.getBalance() < 0 && !account.isInternal()) {
                throw new Refused(HttpStatus.CONFLICT, "Insufficient funds in " + account.getId());
            }
            jdbc.sql("insert into posting (entry_id, account_id, amount) values (?, ?, ?)")
                    .params(newId.get(), posting.account(), posting.amount().minor()).update();
        }
        accounts.flush();
        return true;
    }

    public boolean exists(String reference) {
        return jdbc.sql("select count(*) from journal_entry where reference = ?")
                .param(reference).query(Long.class).single() > 0;
    }

    private void requireSame(JournalEntry entry) {
        List<String> stored = jdbc.sql("""
                select account_id || ' ' || amount from posting p join journal_entry e on e.id = p.entry_id
                where e.reference = ?""").param(entry.reference()).query(String.class).list();
        List<String> wanted = entry.postings().stream().map(p -> p.account() + " " + p.amount().minor()).toList();
        if (!stored.stream().sorted().toList().equals(wanted.stream().sorted().toList())) {
            throw new Refused(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Reference " + entry.reference() + " was already used for something else");
        }
    }
}
