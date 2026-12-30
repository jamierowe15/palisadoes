// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

@Entity
public class Account {

    @Id
    private String id;
    private String owner;
    private String currency;
    private String wallet;
    private String kind;
    @Column(name = "is_open")
    private boolean open;
    private long balance;
    @Version
    private long version;

    protected Account() {}

    Account(String id, String owner, String currency, String wallet) {
        this.id = id;
        this.owner = owner;
        this.currency = currency;
        this.wallet = wallet;
        this.kind = "CUSTOMER";
        this.open = true;
    }

    void add(long minor) {
        balance = Math.addExact(balance, minor);
    }

    void close() {
        open = false;
    }

    boolean isInternal() {
        return "INTERNAL".equals(kind);
    }

    public String getId() { return id; }
    public String getOwner() { return owner; }
    public String getCurrency() { return currency; }
    public String getWallet() { return wallet; }
    public boolean isOpen() { return open; }
    public long getBalance() { return balance; }
}
