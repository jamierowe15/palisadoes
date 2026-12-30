// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.core.JournalEntry;
import ca.palisadoes.core.Money;
import ca.palisadoes.starter.ErrorResponses.Refused;
import ca.palisadoes.starter.Outbox;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Minting: the customer's money goes to TOKENS-IN-TRANSIT (hold), then to TOKENS-ISSUED once the tokens exist
 * (settle), or back to the customer if they never will (release).
 */
@Service
public class LedgerService {

    static final String TRANSIT = "TOKENS-IN-TRANSIT";
    static final String ISSUED = "TOKENS-ISSUED";
    static final String REDEMPTIONS_TOPIC = "ledger.redemptions";

    public record Redemption(String id, String accountId, String wallet, long amount, String status) {}

    private final AccountRepository accounts;
    private final Bookkeeper books;
    private final Outbox outbox;
    private final JdbcClient jdbc;

    LedgerService(AccountRepository accounts, Bookkeeper books, Outbox outbox, JdbcClient jdbc) {
        this.accounts = accounts;
        this.books = books;
        this.outbox = outbox;
        this.jdbc = jdbc;
    }

    @Transactional
    public Account open(String id, String owner, String wallet, Money firstDeposit) {
        if (!accounts.existsById(id)) {
            accounts.saveAndFlush(new Account(id, owner, firstDeposit.currency(), wallet));
        }
        books.book(JournalEntry.move("open:" + id, "CASH-DESK", id, firstDeposit));
        return account(id);
    }

    @Transactional(readOnly = true)
    public Account account(String id) {
        return accounts.findById(id).orElseThrow(() -> new Refused(HttpStatus.NOT_FOUND, "No account " + id));
    }

    @Transactional
    public void hold(String ref, String account, Money amount) {
        books.book(JournalEntry.move("hold:" + ref, account, TRANSIT, amount));
    }

    @Transactional
    public void settle(String ref, Money amount) {
        requireHold(ref);
        if (books.exists("release:" + ref)) {
            throw new Refused(HttpStatus.CONFLICT, "Hold " + ref + " was already released");
        }
        books.book(JournalEntry.move("settle:" + ref, TRANSIT, ISSUED, amount));
    }

    @Transactional
    public void release(String ref, String account, Money amount) {
        requireHold(ref);
        if (books.exists("settle:" + ref)) {
            throw new Refused(HttpStatus.CONFLICT, "Payment " + ref + " is already settled");
        }
        books.book(JournalEntry.move("release:" + ref, TRANSIT, account, amount));
    }

    /** Settle and release both take this row lock, so of two at once the second sees what the first did. */
    private void requireHold(String ref) {
        jdbc.sql("select id from journal_entry where reference = ? for update").param("hold:" + ref)
                .query(Long.class).optional()
                .orElseThrow(() -> new Refused(HttpStatus.NOT_FOUND, "No hold " + ref));
    }

    /** Starts the redemption saga. No service is in charge: each reacts to the other's events. */
    @Transactional
    public Redemption redeem(String id, String accountId, Money amount) {
        Account account = account(accountId);
        int added = jdbc.sql("""
                insert into redemption (id, account_id, amount, status) values (?, ?, ?, 'REQUESTED')
                on conflict do nothing""").params(id, accountId, amount.minor()).update();
        if (added == 1) {
            outbox.publish(REDEMPTIONS_TOPIC, accountId, "redemption.requested", EventJson.write(Map.of(
                    "id", id, "account", accountId, "wallet", account.getWallet(), "amount", amount.minor())));
        }
        return redemption(id);
    }

    @Transactional(readOnly = true)
    public Redemption redemption(String id) {
        return jdbc.sql("""
                select r.id, r.account_id, a.wallet, r.amount, r.status
                from redemption r join account a on a.id = r.account_id where r.id = ?""")
                .param(id).query(Redemption.class).optional()
                .orElseThrow(() -> new Refused(HttpStatus.NOT_FOUND, "No redemption " + id));
    }

    /** The tokens are gone, so the customer must be paid. If the account cannot take the money, ask for the tokens back. */
    @Transactional
    public void tokensBurned(String eventId, String id) {
        if (!outbox.firstTime(eventId)) {
            return;
        }
        Redemption r = redemption(id);
        // If the account closes right after this check, book() refuses, Kafka retries, and the check sees it then.
        if (!jdbc.sql("select is_open from account where id = ?").param(r.accountId()).query(Boolean.class).single()) {
            setStatus(id, "CREDIT_FAILED");
            outbox.publish(REDEMPTIONS_TOPIC, r.accountId(), "redemption.credit-failed", EventJson.write(Map.of(
                    "id", id, "account", r.accountId(), "wallet", r.wallet(), "amount", r.amount())));
            return;
        }
        books.book(JournalEntry.move("redeem:" + id, ISSUED, r.accountId(), Money.cad(r.amount())));
        setStatus(id, "PAID");
    }

    @Transactional
    public void burnFailed(String eventId, String id) {
        if (outbox.firstTime(eventId)) {
            setStatus(id, "BURN_FAILED");
        }
    }

    @Transactional
    public void close(String accountId) {
        accounts.lockAll(List.of(accountId)).forEach(Account::close);
    }

    /** Every mint the ledger has settled, for reconciliation. */
    @Transactional(readOnly = true)
    public Map<String, Money> settled() {
        record Row(String ref, long amount, String currency) {}
        return jdbc.sql("""
                select substr(e.reference, 8) as ref, p.amount, a.currency
                from journal_entry e join posting p on p.entry_id = e.id join account a on a.id = p.account_id
                where e.reference like 'settle:%' and p.amount > 0""")
                .query((rs, n) -> new Row(rs.getString(1), rs.getLong(2), rs.getString(3))).stream()
                .collect(Collectors.toMap(Row::ref, r -> new Money(r.amount(), r.currency())));
    }

    private void setStatus(String id, String status) {
        jdbc.sql("update redemption set status = ? where id = ?").params(status, id).update();
    }
}
