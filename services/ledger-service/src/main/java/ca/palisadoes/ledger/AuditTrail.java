// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.ledger;

import ca.palisadoes.core.AuditLog;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.OptionalInt;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class AuditTrail {

    private final JdbcClient jdbc;

    AuditTrail(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * REQUIRES_NEW: a refused payment rolls back, but the attempt must stay on record.
     *
     * <p>This works because callers reach it through another bean. A method calling its own @Transactional
     * method skips the Spring proxy, and the annotation does nothing.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String actor, String action) {
        jdbc.sql("select pg_advisory_xact_lock(730072)").query((rs, n) -> 0).single();
        String previous = jdbc.sql("select hash from audit_line order by seq desc limit 1")
                .query(String.class).optional().orElse(AuditLog.GENESIS);
        // PostgreSQL keeps microseconds. Hash what will be read back, not what the clock said.
        var line = AuditLog.next(previous, Instant.now().truncatedTo(ChronoUnit.MICROS), actor, action);
        jdbc.sql("insert into audit_line (at, actor, action, previous_hash, hash) values (?, ?, ?, ?, ?)")
                .params(line.at().atOffset(ZoneOffset.UTC), actor, action, previous, line.hash()).update();
    }

    @Transactional(readOnly = true)
    public OptionalInt firstBreak() {
        List<AuditLog.Line> lines = jdbc.sql("select at, actor, action, previous_hash, hash from audit_line order by seq")
                .query((rs, n) -> new AuditLog.Line(rs.getObject(1, OffsetDateTime.class).toInstant(),
                        rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))).list();
        return AuditLog.firstBreak(lines);
    }
}
