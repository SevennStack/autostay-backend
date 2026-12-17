package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.dto.ChargeDraft;
import com.sevennstack.autostay.billing.domain.dto.ChargeResult;
import com.sevennstack.autostay.billing.domain.dto.ChargeStayContext;
import com.sevennstack.autostay.billing.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.billing.domain.repository.BillingRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Reads billing configuration and stay counts using JDBC. */
@Repository
public class DbBillingRepository implements BillingRepository {
    private static final String MINIMUM_VISITS_KEY = "monthly_visit_discount_min_visits";
    private static final String DISCOUNT_PERCENTAGE_KEY = "monthly_visit_discount_percentage";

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
        List<ChargeStayContext> contexts = jdbcTemplate.query("""
                SELECT s.id, s.customer_id, r.branch_id, s.status, s.check_in_at, s.scheduled_end_at,
                       s.stay_shift_id, r.room_type_id, base_rate.room_type_id AS rate_room_type_id,
                       base_rate.stay_shift_id AS rate_stay_shift_id,
                       extra_rate.room_type_id AS overtime_room_type_id,
                       base_rate.amount AS shift_price, extra_rate.hourly_amount AS overtime_hourly_rate,
                       s.surcharge_percentage
                FROM stay s
                JOIN room r ON r.id = s.room_id
                JOIN rate base_rate ON base_rate.id = s.rate_id
                JOIN overtime_rate extra_rate ON extra_rate.id = s.overtime_rate_id
                WHERE s.id = ?
                FOR UPDATE OF s
                """, this::mapChargeStayContext, stayId);
        if (contexts.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(contexts.get(0));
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
    public boolean hasIssuedCharge(int stayId) {
        Boolean issuedChargeExists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM charge WHERE stay_id = ? AND status = 'ISSUED'
                )
                """, Boolean.class, stayId);
        return Objects.requireNonNull(issuedChargeExists, "issued charge check must not be null");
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
                row.getBigDecimal("overtime_hourly_rate"), row.getBigDecimal("surcharge_percentage"));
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
}