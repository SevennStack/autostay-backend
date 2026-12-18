package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.ChargeDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargeDraft;
import com.sevennstack.autostay.billing.domain.dto.ChargePaymentDetails;
import com.sevennstack.autostay.billing.domain.dto.ChargeQuery;
import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.billing.domain.dto.ChargeStayContext;
import com.sevennstack.autostay.billing.domain.enums.ChargeStatus;
import com.sevennstack.autostay.billing.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.billing.domain.repository.BillingRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Reads billing configuration and charge records using JDBC. */
@Repository
public class DbBillingRepository implements BillingRepository {
    private static final String MINIMUM_VISITS_KEY = "monthly_visit_discount_min_visits";
    private static final String DISCOUNT_PERCENTAGE_KEY = "monthly_visit_discount_percentage";
    private static final String CHARGE_SELECT = """
            SELECT c.id, c.receipt_number, c.stay_id, c.cash_register_shift_id, c.charged_at,
                   room.number AS room_number, room_type.name AS room_type, cashier.full_name AS cashier_name,
                   c.shift_price, c.overtime_minutes, c.overtime_intervals, c.overtime_charge,
                   c.consumption_amount, c.discount_percentage, c.discount_amount, c.applied_deposit,
                   c.total,
                   CASE WHEN c.status = 'VOIDED' THEN 0::numeric
                        ELSE GREATEST(c.total - COALESCE((
                            SELECT SUM(payment.amount)
                            FROM payment
                            WHERE payment.charge_id = c.id AND payment.voided = FALSE
                        ), 0), 0)
                   END AS balance_due,
                   c.status
            FROM charge c
            JOIN stay ON stay.id = c.stay_id
            JOIN room ON room.id = stay.room_id
            JOIN rate ON rate.id = stay.rate_id
            JOIN room_type ON room_type.id = rate.room_type_id
            JOIN cash_register_shift register_shift ON register_shift.id = c.cash_register_shift_id
            JOIN user_account cashier ON cashier.id = c.user_id
            """;
    private static final String STAY_BILLING_SELECT = """
            SELECT s.id, s.customer_id, r.branch_id, s.status, s.check_in_at, s.scheduled_end_at,
                   s.stay_shift_id, r.room_type_id, base_rate.room_type_id AS rate_room_type_id,
                   base_rate.stay_shift_id AS rate_stay_shift_id,
                   extra_rate.room_type_id AS overtime_room_type_id,
                   base_rate.amount AS shift_price, extra_rate.hourly_amount AS overtime_hourly_rate,
                   s.surcharge_percentage, r.number AS room_number, room_type.name AS room_type_name,
                   stay_shift.code AS stay_shift_code, stay_shift.name AS stay_shift_name,
                   customer.license_plate, customer.anonymous_code
            FROM stay s
            JOIN room r ON r.id = s.room_id
            JOIN rate base_rate ON base_rate.id = s.rate_id
            JOIN overtime_rate extra_rate ON extra_rate.id = s.overtime_rate_id
            JOIN room_type ON room_type.id = base_rate.room_type_id
            JOIN stay_shift ON stay_shift.id = s.stay_shift_id
            JOIN customer ON customer.id = s.customer_id
            WHERE s.id = ?
            """;
    private static final RowMapper<ChargeRecord> CHARGE_MAPPER = new RowMapper<>() {
        /** Maps the persisted charge and room projection. */
        @Override
        public ChargeRecord mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ChargeRecord(row.getInt("id"), row.getString("receipt_number"), row.getInt("stay_id"),
                    row.getInt("cash_register_shift_id"), row.getTimestamp("charged_at").toInstant(),
                    row.getString("room_number"), row.getString("room_type"), row.getString("cashier_name"),
                    row.getBigDecimal("shift_price"), row.getInt("overtime_minutes"),
                    row.getInt("overtime_intervals"), row.getBigDecimal("overtime_charge"),
                    row.getBigDecimal("consumption_amount"), row.getBigDecimal("discount_percentage"),
                    row.getBigDecimal("discount_amount"), row.getBigDecimal("applied_deposit"),
                    row.getBigDecimal("total"), row.getBigDecimal("balance_due"),
                    ChargeStatus.valueOf(row.getString("status")));
        }
    };
    private static final RowMapper<ChargePaymentDetails> CHARGE_PAYMENT_MAPPER = new RowMapper<>() {
        /** Maps one payment line for a charge receipt. */
        @Override
        public ChargePaymentDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ChargePaymentDetails(row.getInt("id"), row.getString("method_name"),
                    row.getBigDecimal("amount"), row.getBoolean("voided"),
                    row.getTimestamp("paid_at").toInstant());
        }
    };
    private static final RowMapper<ChargeResult> ISSUED_CHARGE_RESULT_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public ChargeResult mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ChargeResult(row.getInt("id"), row.getString("receipt_number"),
                    row.getInt("stay_id"), row.getTimestamp("charged_at").toInstant(),
                    row.getBigDecimal("shift_price"), row.getInt("overtime_minutes"),
                    row.getInt("overtime_intervals"), row.getBigDecimal("overtime_charge"),
                    row.getBigDecimal("consumption_amount"), null,
                    row.getBigDecimal("discount_percentage"), row.getBigDecimal("discount_amount"),
                    row.getBigDecimal("applied_deposit"), row.getBigDecimal("total"));
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the repository with the configured JDBC template.
     *
     * @param jdbcTemplate database access helper
     */
    public DbBillingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Loads and validates both monthly visit discount settings.
     *
     * @return configured threshold and discount percentage
     * @throws InvalidSystemConfigurationException if a setting is missing or invalid
     */
    @Override
    public MonthlyVisitDiscountConfiguration findMonthlyVisitDiscountConfiguration() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT configuration_key, configuration_value
                FROM system_configuration
                WHERE configuration_key IN (?, ?)
                """, MINIMUM_VISITS_KEY, DISCOUNT_PERCENTAGE_KEY);
        Map<String, String> values = new HashMap<>();
        for (Map<String, Object> row : rows) {
            String key = (String) row.get("configuration_key");
            String value = (String) row.get("configuration_value");
            values.put(key, value);
        }

        int minimumVisits = parseMinimumVisits(requireValue(values, MINIMUM_VISITS_KEY));
        BigDecimal discountPercentage = parseDiscountPercentage(requireValue(values, DISCOUNT_PERCENTAGE_KEY));
        try {
            return new MonthlyVisitDiscountConfiguration(minimumVisits, discountPercentage);
        } catch (IllegalArgumentException exception) {
            throw new InvalidSystemConfigurationException("Monthly visit discount configuration is invalid",
                    exception);
        }
    }

    /** Counts completed stays for a customer, excluding the current stay.
     *
     * @param customerId customer whose completed stays are counted
     * @param monthStart inclusive start of the local month as an instant
     * @param monthEnd exclusive end of the local month as an instant
     * @param excludedStayId current stay, which the caller counts exactly once
     * @return number of matching completed stays
     */
    @Override
    public long countCompletedStays(int customerId, Instant monthStart, Instant monthEnd, int excludedStayId) {
        Objects.requireNonNull(monthStart, "monthStart must not be null");
        Objects.requireNonNull(monthEnd, "monthEnd must not be null");
        if (customerId < 1 || excludedStayId < 1) {
            throw new IllegalArgumentException("customerId and excludedStayId must be positive");
        }
        if (!monthStart.isBefore(monthEnd)) {
            throw new IllegalArgumentException("monthStart must be before monthEnd");
        }

        Long completedStayCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM stay
                WHERE customer_id = ?
                  AND status = 'COMPLETED'
                  AND check_in_at >= ?
                  AND check_in_at < ?
                  AND id <> ?
                """, Long.class, customerId, Timestamp.from(monthStart), Timestamp.from(monthEnd), excludedStayId);
        return Objects.requireNonNull(completedStayCount, "completed stay count must not be null");
    }

    /** Locks the stay and loads the historical price snapshot required for a charge.
     *
     * @param stayId stay identifier
     * @return the stay context, if it exists
     */
    @Override
    public Optional<ChargeStayContext> findStayForCharge(int stayId) {
        List<ChargeStayContext> contexts = jdbcTemplate.query(
                STAY_BILLING_SELECT + " FOR UPDATE OF s", this::mapChargeStayContext, stayId);
        if (contexts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(contexts.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ChargeStayContext> findStayForPreview(int stayId) {
        List<ChargeStayContext> contexts = jdbcTemplate.query(STAY_BILLING_SELECT,
                this::mapChargeStayContext, stayId);
        if (contexts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(contexts.getFirst());
    }

    /** Locks an open register shift owned by the authenticated cashier at the stay's branch.
     *
     * @param cashRegisterShiftId cash register shift identifier
     * @param userId authenticated cashier identifier
     * @param branchId stay branch identifier
     * @return whether the matching register shift is open
     */
    @Override
    public boolean lockOpenCashRegisterShift(int cashRegisterShiftId, int userId, int branchId) {
        List<Map<String, Object>> registerShifts = jdbcTemplate.queryForList("""
                SELECT id
                FROM cash_register_shift
                WHERE id = ? AND user_id = ? AND branch_id = ? AND status = 'OPEN'
                FOR UPDATE
                """, cashRegisterShiftId, userId, branchId);
        return !registerShifts.isEmpty();
    }

    /** Checks whether the stay already has an issued charge.
     *
     * @param stayId stay identifier
     * @return whether an issued charge exists
     */
    @Override
    public boolean hasIssuedCharge(int stayId, int branchId) {
        Boolean issuedChargeExists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1
                    FROM charge
                    JOIN stay ON stay.id = charge.stay_id
                    JOIN room ON room.id = stay.room_id
                    WHERE charge.stay_id = ? AND room.branch_id = ? AND charge.status = 'ISSUED'
                )
                """, Boolean.class, stayId, branchId);
        return Objects.requireNonNull(issuedChargeExists, "issued charge check must not be null");
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ChargeResult> findIssuedChargeForStay(int stayId, int branchId) {
        List<ChargeResult> charges = jdbcTemplate.query("""
                SELECT charge.id, charge.receipt_number, charge.stay_id, charge.charged_at,
                       charge.shift_price, charge.overtime_minutes, charge.overtime_intervals,
                       charge.overtime_charge, charge.consumption_amount, charge.discount_percentage,
                       charge.discount_amount, charge.applied_deposit, charge.total
                FROM charge
                JOIN stay ON stay.id = charge.stay_id
                JOIN room ON room.id = stay.room_id
                WHERE charge.stay_id = ? AND room.branch_id = ? AND charge.status = 'ISSUED'
                FOR UPDATE OF charge
                """, ISSUED_CHARGE_RESULT_MAPPER, stayId, branchId);
        if (charges.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(charges.getFirst());
    }

    /** Stores the charge breakdown and returns the generated charge identifier.
     *
     * @param draft validated charge values
     * @param visitCount eligible monthly visits including the current stay
     * @return persisted charge and its breakdown
     */
    @Override
    public ChargeResult saveCharge(ChargeDraft draft, long visitCount) {
        Integer chargeId = jdbcTemplate.queryForObject("""
                INSERT INTO charge (receipt_number, stay_id, cash_register_shift_id, user_id, charged_at,
                                    shift_price, overtime_minutes, overtime_intervals, overtime_charge,
                                    consumption_amount, discount_percentage, discount_amount, applied_deposit, total)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Integer.class,
                draft.receiptNumber(), draft.stayId(), draft.cashRegisterShiftId(), draft.userId(),
                Timestamp.from(draft.chargedAt()), draft.shiftPrice(), draft.overtimeMinutes(),
                draft.overtimeIntervals(), draft.overtimeCharge(), draft.consumptionAmount(),
                draft.discountPercentage(), draft.discountAmount(), draft.appliedDeposit(), draft.total());
        return new ChargeResult(Objects.requireNonNull(chargeId, "charge id must not be null"),
                draft.receiptNumber(), draft.stayId(), draft.chargedAt(), draft.shiftPrice(),
                draft.overtimeMinutes(), draft.overtimeIntervals(), draft.overtimeCharge(),
                draft.consumptionAmount(), visitCount, draft.discountPercentage(), draft.discountAmount(),
                draft.appliedDeposit(), draft.total());
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<ChargeDetails> findCharges(int branchId, Integer cashRegisterShiftId,
            ChargeQuery query) {
        StringBuilder where = new StringBuilder(" WHERE register_shift.branch_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        addChargeFilters(where, parameters, cashRegisterShiftId, query);

        Long totalRows = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM charge c "
                + "JOIN stay ON stay.id = c.stay_id JOIN room ON room.id = stay.room_id "
                + "JOIN cash_register_shift register_shift ON register_shift.id = c.cash_register_shift_id"
                + where, Long.class, parameters.toArray());
        long total = Objects.requireNonNull(totalRows, "charge count must not be null");

        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(query.size());
        pageParameters.add(query.offset());
        List<ChargeRecord> records = jdbcTemplate.query(CHARGE_SELECT + where
                + " ORDER BY c.charged_at DESC, c.id DESC LIMIT ? OFFSET ?",
                CHARGE_MAPPER, pageParameters.toArray());
        List<ChargeDetails> content = loadChargePayments(records);
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ChargeDetails> findCharge(int chargeId, int branchId, Integer cashRegisterShiftId) {
        StringBuilder where = new StringBuilder(" WHERE register_shift.branch_id = ? AND c.id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        parameters.add(chargeId);
        if (cashRegisterShiftId != null) {
            where.append(" AND c.cash_register_shift_id = ?");
            parameters.add(cashRegisterShiftId);
        }

        List<ChargeRecord> records = jdbcTemplate.query(CHARGE_SELECT + where, CHARGE_MAPPER,
                parameters.toArray());
        if (records.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(loadChargePayments(records).getFirst());
    }

    /** Appends optional charge filters and their bound SQL parameters. */
    private void addChargeFilters(StringBuilder where, List<Object> parameters,
            Integer cashRegisterShiftId, ChargeQuery query) {
        if (cashRegisterShiftId != null) {
            where.append(" AND c.cash_register_shift_id = ?");
            parameters.add(cashRegisterShiftId);
        }
        if (query.status() != null) {
            where.append(" AND c.status = ?");
            parameters.add(query.status().name());
        }
        if (query.from() != null) {
            where.append(" AND c.charged_at >= ?");
            parameters.add(Timestamp.from(query.from()));
        }
        if (query.to() != null) {
            where.append(" AND c.charged_at <= ?");
            parameters.add(Timestamp.from(query.to()));
        }
    }

    /** Loads payment lines for a page of charges with one batched query. */
    private List<ChargeDetails> loadChargePayments(List<ChargeRecord> records) {
        if (records.isEmpty()) {
            return List.of();
        }

        StringBuilder placeholders = new StringBuilder();
        List<Object> paymentParameters = new ArrayList<>();
        Map<Integer, List<ChargePaymentDetails>> paymentsByCharge = new HashMap<>();
        for (int index = 0; index < records.size(); index++) {
            if (index > 0) {
                placeholders.append(", ");
            }
            placeholders.append("?");
            int chargeId = records.get(index).chargeId();
            paymentParameters.add(chargeId);
            paymentsByCharge.put(chargeId, new ArrayList<>());
        }

        // Fetch all receipt payment lines in one query to avoid one lookup per charge.
        String paymentSql = """
                SELECT payment.id, payment.charge_id, payment_method.name AS method_name,
                       payment.amount, payment.voided, payment.paid_at
                FROM payment
                JOIN payment_method ON payment_method.id = payment.payment_method_id
                WHERE payment.charge_id IN (
                """ + placeholders + ") ORDER BY payment.charge_id, payment.paid_at, payment.id";
        List<ChargePaymentRow> paymentRows = jdbcTemplate.query(paymentSql, new RowMapper<>() {
            /** Maps the charge identifier with its payment line. */
            @Override
            public ChargePaymentRow mapRow(ResultSet row, int rowNumber) throws SQLException {
                return new ChargePaymentRow(row.getInt("charge_id"),
                        CHARGE_PAYMENT_MAPPER.mapRow(row, rowNumber));
            }
        }, paymentParameters.toArray());
        for (ChargePaymentRow paymentRow : paymentRows) {
            paymentsByCharge.get(paymentRow.chargeId()).add(paymentRow.payment());
        }

        List<ChargeDetails> details = new ArrayList<>();
        for (ChargeRecord record : records) {
            details.add(record.toDetails(paymentsByCharge.get(record.chargeId())));
        }
        return details;
    }

    /** Maps the locked stay and its historical price values from one result row.
     *
     * @param row result row
     * @param rowNumber result row index
     * @return mapped billing context
     * @throws SQLException if a database value cannot be read
     */
    private ChargeStayContext mapChargeStayContext(ResultSet row, int rowNumber) throws SQLException {
        return new ChargeStayContext(row.getInt("id"), row.getInt("customer_id"), row.getInt("branch_id"),
                row.getString("status"), row.getTimestamp("check_in_at").toInstant(),
                row.getTimestamp("scheduled_end_at").toInstant(), row.getInt("stay_shift_id"),
                row.getInt("room_type_id"), row.getInt("rate_room_type_id"), row.getInt("rate_stay_shift_id"),
                row.getInt("overtime_room_type_id"), row.getBigDecimal("shift_price"),
                row.getBigDecimal("overtime_hourly_rate"), row.getBigDecimal("surcharge_percentage"),
                row.getString("room_number"), row.getString("room_type_name"),
                row.getString("stay_shift_code"), row.getString("stay_shift_name"),
                row.getString("license_plate"), row.getString("anonymous_code"));
    }

    /** Returns the required setting or fails instead of applying an implicit default.
     *
     * @param values loaded configuration values
     * @param key required configuration key
     * @return configured string value
     */
    private String requireValue(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null || value.isBlank()) {
            throw new InvalidSystemConfigurationException("Required system configuration is missing: " + key);
        }
        return value;
    }

    /** Parses the visit threshold from its stored string value.
     *
     * @param value stored threshold
     * @return parsed visit threshold
     */
    private int parseMinimumVisits(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new InvalidSystemConfigurationException(
                    "System configuration is not a valid integer: " + MINIMUM_VISITS_KEY,
                    exception);
        }
    }

    /** Parses the discount percentage from its stored string value.
     *
     * @param value stored percentage
     * @return parsed discount percentage
     */
    private BigDecimal parseDiscountPercentage(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new InvalidSystemConfigurationException("System configuration is not a valid decimal: "
                    + DISCOUNT_PERCENTAGE_KEY, exception);
        }
    }

    /** Holds a charge row before its batched payment lines are attached. */
    private record ChargeRecord(int chargeId, String receiptNumber, int stayId, int cashRegisterShiftId,
            Instant chargedAt, String roomNumber, String roomType, String cashierName,
            BigDecimal shiftPrice, int overtimeMinutes, int overtimeIntervals, BigDecimal overtimeCharge,
            BigDecimal consumptionAmount, BigDecimal discountPercentage, BigDecimal discountAmount,
            BigDecimal appliedDeposit, BigDecimal total, BigDecimal balanceDue, ChargeStatus status) {
        /** Builds a domain projection with its payment history. */
        private ChargeDetails toDetails(List<ChargePaymentDetails> payments) {
            return new ChargeDetails(chargeId, receiptNumber, stayId, cashRegisterShiftId, chargedAt,
                    roomNumber, roomType, cashierName, shiftPrice, overtimeMinutes, overtimeIntervals,
                    overtimeCharge, consumptionAmount, discountPercentage, discountAmount, appliedDeposit,
                    total, balanceDue, status, payments);
        }
    }

    /** Associates a charge identifier with one payment line. */
    private record ChargePaymentRow(int chargeId, ChargePaymentDetails payment) {
    }
}