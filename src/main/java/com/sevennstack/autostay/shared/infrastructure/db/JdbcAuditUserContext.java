package com.sevennstack.autostay.shared.infrastructure.db;

import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Sets the transaction-local user consumed by PostgreSQL audit triggers. */
@Repository
public class JdbcAuditUserContext implements AuditUserContext {
    private final JdbcTemplate jdbcTemplate;

    /** Creates the audit context adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public JdbcAuditUserContext(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Associates subsequent audited writes in the transaction with the actor.
     *
     * @param userId authenticated user identifier
     */
    @Override
    public void setCurrentUser(int userId) {
        jdbcTemplate.queryForObject("SELECT set_config('app.user_id', ?, true)", String.class,
                Integer.toString(userId));
    }

    /** {@inheritDoc} */
    @Override
    public void clearCurrentUser() {
        jdbcTemplate.queryForObject("SELECT set_config('app.user_id', '', true)", String.class);
    }
}