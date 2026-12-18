package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.ChargePaymentTarget;
import com.sevennstack.autostay.billing.domain.dto.PaymentDetails;
import com.sevennstack.autostay.billing.domain.dto.PaymentDraft;
import com.sevennstack.autostay.billing.domain.dto.PaymentMethodDetails;
import com.sevennstack.autostay.billing.domain.dto.ReservationPaymentTarget;
import com.sevennstack.autostay.billing.domain.repository.PaymentRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Implements payment persistence with PostgreSQL and JDBC. */
@Repository
public class DbPaymentRepository implements PaymentRepository {
    private static final String PAYMENT_SELECT = """
            SELECT p.id, p.charge_id, p.reservation_id, p.cash_register_shift_id,
                   p.payment_method_id, pm.code AS payment_method_code, p.amount, p.reference,
                   p.user_id, p.paid_at, p.voided
            FROM payment p
            JOIN payment_method pm ON pm.id = p.payment_method_id
            """;

    private final JdbcTemplate jdbcTemplate;

    /** Creates the payment JDBC adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public DbPaymentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ChargePaymentTarget> findChargeForUpdate(int chargeId) {
        List<ChargePaymentTarget> matches = jdbcTemplate.query("""
                SELECT c.id, c.receipt_number, c.stay_id, r.branch_id, c.status AS charge_status,
                       s.status AS stay_status, c.total
                FROM charge c
                JOIN stay s ON s.id = c.stay_id
                JOIN room r ON r.id = s.room_id
                WHERE c.id = ?
                FOR UPDATE OF s, c
                """, CHARGE_TARGET_MAPPER, chargeId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ChargePaymentTarget> findCharge(int chargeId) {
        List<ChargePaymentTarget> matches = jdbcTemplate.query("""
                SELECT c.id, c.receipt_number, c.stay_id, r.branch_id, c.status AS charge_status,
                       s.status AS stay_status, c.total
                FROM charge c
                JOIN stay s ON s.id = c.stay_id
                JOIN room r ON r.id = s.room_id
                WHERE c.id = ?
                """, CHARGE_TARGET_MAPPER, chargeId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ReservationPaymentTarget> findReservationForUpdate(int reservationId) {
        List<ReservationPaymentTarget> matches = jdbcTemplate.query("""
                SELECT rsv.id, room.branch_id, rsv.status, rsv.deposit_amount
                FROM reservation rsv
                JOIN room ON room.id = rsv.room_id
                WHERE rsv.id = ?
                FOR UPDATE OF rsv
                """, RESERVATION_TARGET_MAPPER, reservationId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ReservationPaymentTarget> findReservation(int reservationId) {
        List<ReservationPaymentTarget> matches = jdbcTemplate.query("""
                SELECT rsv.id, room.branch_id, rsv.status, rsv.deposit_amount
                FROM reservation rsv
                JOIN room ON room.id = rsv.room_id
                WHERE rsv.id = ?
                """, RESERVATION_TARGET_MAPPER, reservationId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal sumPaymentsForCharge(int chargeId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(amount), 0)
                FROM payment
                WHERE charge_id = ? AND voided = FALSE
                """, BigDecimal.class, chargeId);
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal sumPaymentsForReservation(int reservationId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(amount), 0)
                FROM payment
                WHERE reservation_id = ? AND voided = FALSE
                """, BigDecimal.class, reservationId);
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal sumNetPaymentsForReservation(int reservationId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(payment.amount - COALESCE(refunds.total, 0)), 0)
                FROM payment
                LEFT JOIN (
                    SELECT payment_id, SUM(amount) AS total
                    FROM payment_refund
                    GROUP BY payment_id
                ) refunds ON refunds.payment_id = payment.id
                WHERE payment.reservation_id = ? AND payment.voided = FALSE
                """, BigDecimal.class, reservationId);
    }

    /** {@inheritDoc} */
    @Override
    public List<PaymentDetails> findActivePaymentsForReservationForUpdate(int reservationId) {
        return jdbcTemplate.query(PAYMENT_SELECT + " WHERE p.reservation_id = ? AND p.voided = FALSE"
                + " ORDER BY p.id FOR UPDATE OF p", PAYMENT_MAPPER, reservationId);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<PaymentMethodDetails> findPaymentMethod(String code) {
        List<PaymentMethodDetails> matches = jdbcTemplate.query("""
                SELECT id, code, name, is_cash
                FROM payment_method
                WHERE code = ?
                """, PAYMENT_METHOD_MAPPER, code);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public List<PaymentMethodDetails> findPaymentMethods() {
        return jdbcTemplate.query("""
                SELECT id, code, name, is_cash
                FROM payment_method
                ORDER BY id
                """, PAYMENT_METHOD_MAPPER);
    }

    /** {@inheritDoc} */
    @Override
    public PaymentDetails create(PaymentDraft draft) {
        Integer paymentId = jdbcTemplate.queryForObject("""
                INSERT INTO payment (cash_register_shift_id, payment_method_id, charge_id, reservation_id,
                                     amount, reference, user_id, paid_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Integer.class, draft.cashRegisterShiftId(), draft.paymentMethodId(), draft.chargeId(),
                draft.reservationId(), draft.amount(), draft.reference(), draft.userId(),
                Timestamp.from(draft.paidAt()));
        return findById(paymentId).orElseThrow();
    }

    /** {@inheritDoc} */
    @Override
    public Optional<PaymentDetails> findById(int paymentId) {
        List<PaymentDetails> matches = jdbcTemplate.query(PAYMENT_SELECT + " WHERE p.id = ?",
                PAYMENT_MAPPER, paymentId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public Optional<PaymentDetails> findByIdForUpdate(int paymentId) {
        List<PaymentDetails> matches = jdbcTemplate.query(PAYMENT_SELECT
                + " WHERE p.id = ? FOR UPDATE OF p", PAYMENT_MAPPER, paymentId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public boolean voidPayment(int paymentId) {
        int updated = jdbcTemplate.update("""
                UPDATE payment
                SET voided = TRUE
                WHERE id = ? AND voided = FALSE
                """, paymentId);
        return updated == 1;
    }

    /** Maps a locked charge row to its payment-validation context. */
    private static final RowMapper<ChargePaymentTarget> CHARGE_TARGET_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public ChargePaymentTarget mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ChargePaymentTarget(row.getInt("id"), row.getString("receipt_number"),
                    row.getInt("stay_id"), row.getInt("branch_id"), row.getString("charge_status"),
                    row.getString("stay_status"), row.getBigDecimal("total"));
        }
    };

    /** Maps a locked reservation row to its payment-validation context. */
    private static final RowMapper<ReservationPaymentTarget> RESERVATION_TARGET_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public ReservationPaymentTarget mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ReservationPaymentTarget(row.getInt("id"), row.getInt("branch_id"),
                    row.getString("status"), row.getBigDecimal("deposit_amount"));
        }
    };

    /** Maps a configured payment method row. */
    private static final RowMapper<PaymentMethodDetails> PAYMENT_METHOD_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public PaymentMethodDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new PaymentMethodDetails(row.getObject("id", Short.class), row.getString("code"),
                    row.getString("name"), row.getBoolean("is_cash"));
        }
    };

    /** Maps a payment row and its stable method code. */
    private static final RowMapper<PaymentDetails> PAYMENT_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public PaymentDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            Timestamp paidAt = row.getTimestamp("paid_at");
            return new PaymentDetails(row.getInt("id"), row.getObject("charge_id", Integer.class),
                    row.getObject("reservation_id", Integer.class), row.getInt("cash_register_shift_id"),
                    row.getObject("payment_method_id", Short.class), row.getString("payment_method_code"),
                    row.getBigDecimal("amount"), row.getString("reference"), row.getInt("user_id"),
                    paidAt.toInstant(), row.getBoolean("voided"));
        }
    };
}