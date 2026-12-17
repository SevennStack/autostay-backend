package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.RefundDetails;
import com.sevennstack.autostay.billing.domain.dto.RefundDraft;
import com.sevennstack.autostay.billing.domain.repository.RefundRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Persists refund movements using PostgreSQL and JDBC. */
@Repository
public class DbRefundRepository implements RefundRepository {
    private static final String REFUND_SELECT = """
            SELECT pr.id, pr.payment_id, pr.reference, pr.cash_register_shift_id,
                   pm.code AS payment_method_code,
                   pr.amount, pr.user_id, pr.refunded_at
            FROM payment_refund pr
            JOIN payment_method pm ON pm.id = pr.payment_method_id
            """;

    private static final RowMapper<RefundDetails> REFUND_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public RefundDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new RefundDetails(row.getInt("id"), row.getInt("payment_id"), row.getString("reference"),
                    row.getInt("cash_register_shift_id"), row.getString("payment_method_code"),
                    row.getBigDecimal("amount"), row.getInt("user_id"),
                    row.getTimestamp("refunded_at").toInstant());
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the refund JDBC adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public DbRefundRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal sumRefundsForPayment(int paymentId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(amount), 0)
                FROM payment_refund
                WHERE payment_id = ?
                """, BigDecimal.class, paymentId);
    }

    /** {@inheritDoc} */
    @Override
    public RefundDetails create(RefundDraft draft) {
        Integer refundId = jdbcTemplate.queryForObject("""
                INSERT INTO payment_refund (payment_id, reference, cash_register_shift_id, payment_method_id,
                    amount, user_id, refunded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Integer.class, draft.paymentId(), draft.reference(), draft.cashRegisterShiftId(),
                draft.paymentMethodId(), draft.amount(), draft.userId(), Timestamp.from(draft.refundedAt()));
        Optional<RefundDetails> refund = findById(refundId);
        if (refund.isEmpty()) {
            throw new IllegalStateException("Refund insert did not return a persisted record");
        }
        return refund.get();
    }

    /** {@inheritDoc} */
    @Override
    public Optional<RefundDetails> findById(int id) {
        List<RefundDetails> refunds = jdbcTemplate.query(REFUND_SELECT + " WHERE pr.id = ?",
                REFUND_MAPPER, id);
        if (refunds.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(refunds.getFirst());
    }
}