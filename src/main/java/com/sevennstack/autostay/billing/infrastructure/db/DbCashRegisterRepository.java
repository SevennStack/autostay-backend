package com.sevennstack.autostay.billing.infrastructure.db;

import com.sevennstack.autostay.billing.domain.dto.CashRegisterDetails;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterQuery;
import com.sevennstack.autostay.billing.domain.dto.CashRegisterReopeningDetails;
import com.sevennstack.autostay.billing.domain.dto.CashPaymentMethodSummary;
import com.sevennstack.autostay.billing.domain.dto.CashMovementSummary;
import com.sevennstack.autostay.billing.domain.dto.StaffShiftDetails;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterSort;
import com.sevennstack.autostay.billing.domain.enums.CashRegisterStatus;
import com.sevennstack.autostay.billing.domain.repository.CashRegisterRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Implements cash-register persistence with PostgreSQL and JDBC. */
@Repository
public class DbCashRegisterRepository implements CashRegisterRepository {
    private static final String SELECT_COLUMNS = """
            SELECT crs.id, crs.branch_id, crs.user_id, crs.staff_shift_id, ss.name AS staff_shift_name,
                   cashier.full_name AS cashier_name,
                   ss.start_time, ss.end_time, crs.opened_at, crs.opening_amount, crs.status,
                   crs.closed_at, crs.closed_by, crs.expected_cash, crs.declared_cash, crs.difference,
                   crs.closing_comment
            FROM cash_register_shift crs
            JOIN staff_shift ss ON ss.id = crs.staff_shift_id
            JOIN user_account cashier ON cashier.id = crs.user_id
            """;

    private final JdbcTemplate jdbcTemplate;

    /** Creates the cash-register JDBC adapter.
     *
     * @param jdbcTemplate database access helper
     */
    public DbCashRegisterRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<CashRegisterDetails> findCurrent(int branchId, int userId) {
        List<CashRegisterDetails> matches = jdbcTemplate.query(SELECT_COLUMNS + """
                WHERE crs.branch_id = ? AND crs.user_id = ? AND crs.status = 'OPEN'
                ORDER BY crs.opened_at DESC, crs.id DESC
                """, CASH_REGISTER_MAPPER, branchId, userId);
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        if (matches.size() > 1) {
            throw new ConflictException("multiple_open_cash_registers");
        }
        return Optional.of(withReopenings(matches).getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<CashRegisterDetails> findByBranch(int branchId, CashRegisterQuery query) {
        StringBuilder where = new StringBuilder(" WHERE crs.branch_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        if (query.userId() != null) {
            where.append(" AND crs.user_id = ?");
            parameters.add(query.userId());
        }
        if (query.status() != null) {
            where.append(" AND crs.status = ?");
            parameters.add(query.status().name());
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*) FROM cash_register_shift crs" + where,
                Long.class, parameters.toArray());
        String column;
        switch (query.sort()) {
            case ID:
                column = "crs.id";
                break;
            case OPENED_AT:
                column = "crs.opened_at";
                break;
            case STATUS:
                column = "crs.status";
                break;
            default:
                throw new IllegalStateException("Unsupported cash-register sort option");
        }
        String direction = query.direction().name();
        String tieBreaker = query.sort() == CashRegisterSort.ID ? "" : ", crs.id " + direction;
        String order = " ORDER BY " + column + " " + direction + tieBreaker;
        parameters.add(query.size());
        parameters.add(query.offset());
        List<CashRegisterDetails> content = jdbcTemplate.query(SELECT_COLUMNS + where + order
                        + " LIMIT ? OFFSET ?", CASH_REGISTER_MAPPER, parameters.toArray());
        return new PageResult<>(withReopenings(content), query.page(), query.size(), total);
    }

    /** {@inheritDoc} */
    @Override
    public List<StaffShiftDetails> findStaffShifts() {
        return jdbcTemplate.query("""
                SELECT id, name, start_time, end_time
                FROM staff_shift
                ORDER BY start_time, id
                """, STAFF_SHIFT_MAPPER);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<CashRegisterDetails> findById(int id) {
        List<CashRegisterDetails> matches = jdbcTemplate.query(SELECT_COLUMNS + " WHERE crs.id = ?",
                CASH_REGISTER_MAPPER, id);
        return firstOrEmpty(withReopenings(matches));
    }

    /** {@inheritDoc} */
    @Override
    public boolean lockStaffShift(int staffShiftId) {
        List<Integer> matches = jdbcTemplate.queryForList(
                "SELECT id FROM staff_shift WHERE id = ? FOR UPDATE", Integer.class, staffShiftId);
        return !matches.isEmpty();
    }

    /** {@inheritDoc} */
    @Override
    public boolean hasOpenShift(int userId, int staffShiftId) {
        Boolean exists = jdbcTemplate.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM cash_register_shift
                    WHERE user_id = ? AND staff_shift_id = ? AND status = 'OPEN'
                )
                """, Boolean.class, userId, staffShiftId);
        return Boolean.TRUE.equals(exists);
    }

    /** {@inheritDoc} */
    @Override
    public CashRegisterDetails create(int branchId, int userId, int staffShiftId, Instant openedAt,
            BigDecimal openingAmount) {
        Integer id = jdbcTemplate.queryForObject("""
                INSERT INTO cash_register_shift (branch_id, user_id, staff_shift_id, opened_at, opening_amount)
                VALUES (?, ?, ?, ?, ?) RETURNING id
                """, Integer.class, branchId, userId, staffShiftId, Timestamp.from(openedAt), openingAmount);
        return findById(id).orElseThrow();
    }

    /** {@inheritDoc} */
    @Override
    public Optional<CashRegisterDetails> findByIdForUpdate(int id) {
        List<CashRegisterDetails> matches = jdbcTemplate.query(SELECT_COLUMNS + " WHERE crs.id = ? FOR UPDATE OF crs",
                CASH_REGISTER_MAPPER, id);
        return firstOrEmpty(withReopenings(matches));
    }

    /** {@inheritDoc} */
    @Override
    public BigDecimal calculateExpectedCash(int cashRegisterShiftId) {
        return calculateCashTotals(cashRegisterShiftId).expectedCash();
    }

    /** {@inheritDoc} */
    @Override
    public CashMovementSummary calculateCashMovements(int cashRegisterShiftId) {
        CashMovementSummary totals = calculateCashTotals(cashRegisterShiftId);
        List<CashPaymentMethodSummary> methodBreakdown = jdbcTemplate.query("""
                WITH payment_totals AS (
                    SELECT payment_method_id, SUM(amount) AS total
                    FROM payment
                    WHERE cash_register_shift_id = ? AND voided = FALSE
                    GROUP BY payment_method_id
                ), refund_totals AS (
                    SELECT payment_method_id, SUM(amount) AS total
                    FROM payment_refund
                    WHERE cash_register_shift_id = ?
                    GROUP BY payment_method_id
                )
                SELECT pm.code, pm.name, pm.is_cash,
                       COALESCE(pt.total, 0) AS payment_amount,
                       COALESCE(rt.total, 0) AS refund_amount
                FROM payment_method pm
                LEFT JOIN payment_totals pt ON pt.payment_method_id = pm.id
                LEFT JOIN refund_totals rt ON rt.payment_method_id = pm.id
                ORDER BY pm.id
                """, CASH_METHOD_SUMMARY_MAPPER, cashRegisterShiftId, cashRegisterShiftId);
        return new CashMovementSummary(totals.cashPayments(), totals.cashRefunds(), totals.expectedCash(),
                methodBreakdown);
    }

    /** Calculates cash-only totals used for drawer reconciliation. */
    private CashMovementSummary calculateCashTotals(int cashRegisterShiftId) {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE((
                    SELECT SUM(p.amount)
                    FROM payment p
                    JOIN payment_method pm ON pm.id = p.payment_method_id
                    WHERE p.cash_register_shift_id = crs.id AND p.voided = FALSE AND pm.is_cash = TRUE
                ), 0) AS cash_payments,
                COALESCE((
                    SELECT SUM(pr.amount)
                    FROM payment_refund pr
                    JOIN payment_method pm ON pm.id = pr.payment_method_id
                    WHERE pr.cash_register_shift_id = crs.id AND pm.is_cash = TRUE
                ), 0) AS cash_refunds,
                crs.opening_amount + COALESCE((
                    SELECT SUM(p.amount)
                    FROM payment p
                    JOIN payment_method pm ON pm.id = p.payment_method_id
                    WHERE p.cash_register_shift_id = crs.id AND p.voided = FALSE AND pm.is_cash = TRUE
                ), 0) - COALESCE((
                    SELECT SUM(pr.amount)
                    FROM payment_refund pr
                    JOIN payment_method pm ON pm.id = pr.payment_method_id
                    WHERE pr.cash_register_shift_id = crs.id AND pm.is_cash = TRUE
                ), 0) AS expected_cash
                FROM cash_register_shift crs
                WHERE crs.id = ?
                """, new RowMapper<>() {
            /** {@inheritDoc} */
            @Override
            public CashMovementSummary mapRow(ResultSet row, int rowNumber) throws SQLException {
                return new CashMovementSummary(row.getBigDecimal("cash_payments"),
                        row.getBigDecimal("cash_refunds"), row.getBigDecimal("expected_cash"), List.of());
            }
        }, cashRegisterShiftId);
    }

    /** {@inheritDoc} */
    @Override
    public CashRegisterDetails close(int id, int closedBy, Instant closedAt, BigDecimal expectedCash,
            BigDecimal declaredCash, String closingComment) {
        int updated = jdbcTemplate.update("""
                UPDATE cash_register_shift
                SET status = 'CLOSED', closed_at = ?, closed_by = ?, expected_cash = ?,
                    declared_cash = ?, closing_comment = ?
                WHERE id = ? AND status = 'OPEN'
                """, Timestamp.from(closedAt), closedBy, expectedCash, declaredCash, closingComment, id);
        if (updated != 1) {
            throw new ConflictException("cash_register_not_open");
        }
        return findById(id).orElseThrow();
    }

    /** {@inheritDoc} */
    @Override
    public void addReopening(int cashRegisterShiftId, int managerId, Instant reopenedAt, String reason,
            BigDecimal previousDifference) {
        jdbcTemplate.update("""
                INSERT INTO cash_register_reopening
                    (cash_register_shift_id, manager_id, reopened_at, reason, previous_difference)
                VALUES (?, ?, ?, ?, ?)
                """, cashRegisterShiftId, managerId, Timestamp.from(reopenedAt), reason, previousDifference);
    }

    /** {@inheritDoc} */
    @Override
    public CashRegisterDetails reopen(int id) {
        int updated = jdbcTemplate.update("""
                UPDATE cash_register_shift
                SET status = 'OPEN', closed_at = NULL, closed_by = NULL, expected_cash = NULL,
                    declared_cash = NULL, closing_comment = NULL
                WHERE id = ? AND status = 'CLOSED'
                """, id);
        if (updated != 1) {
            throw new ConflictException("cash_register_not_closed");
        }
        return findById(id).orElseThrow();
    }

    /** Loads reopening histories for a set of registers with one branch-scoped batch query. */
    private List<CashRegisterDetails> withReopenings(List<CashRegisterDetails> registers) {
        if (registers.isEmpty()) {
            return List.of();
        }

        List<Integer> registerIds = new ArrayList<>();
        StringBuilder placeholders = new StringBuilder();
        for (CashRegisterDetails register : registers) {
            registerIds.add(register.id());
            if (!placeholders.isEmpty()) {
                placeholders.append(", ");
            }
            placeholders.append("?");
        }

        String sql = """
                SELECT reopening.id, reopening.cash_register_shift_id, reopening.manager_id,
                       manager.full_name AS manager_name, reopening.reopened_at, reopening.reason,
                       reopening.previous_difference
                FROM cash_register_reopening reopening
                JOIN user_account manager ON manager.id = reopening.manager_id
                WHERE reopening.cash_register_shift_id IN (%s)
                ORDER BY reopening.reopened_at DESC, reopening.id DESC
                """.formatted(placeholders);
        List<CashRegisterReopeningRow> rows = jdbcTemplate.query(sql, CASH_REGISTER_REOPENING_MAPPER,
                registerIds.toArray());

        Map<Integer, List<CashRegisterReopeningDetails>> histories = new HashMap<>();
        for (Integer registerId : registerIds) {
            histories.put(registerId, new ArrayList<>());
        }
        for (CashRegisterReopeningRow row : rows) {
            histories.get(row.registerId()).add(row.details());
        }

        List<CashRegisterDetails> result = new ArrayList<>();
        for (CashRegisterDetails register : registers) {
            result.add(withReopenings(register, histories.get(register.id())));
        }
        return result;
    }

    /** Rebuilds the register projection with its immutable reopening history. */
    private CashRegisterDetails withReopenings(CashRegisterDetails register,
            List<CashRegisterReopeningDetails> reopenings) {
        return new CashRegisterDetails(register.id(), register.branchId(), register.userId(),
                register.cashierName(), register.staffShiftId(), register.staffShiftName(), register.shiftStart(),
                register.shiftEnd(), register.openedAt(), register.openingAmount(), register.status(),
                register.closedAt(), register.closedBy(), register.expectedCash(), register.declaredCash(),
                register.difference(), register.closingComment(), reopenings);
    }

    /** Maps one database row into a cash-register domain record. */
    private static final RowMapper<CashRegisterDetails> CASH_REGISTER_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public CashRegisterDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            Timestamp closedAt = row.getTimestamp("closed_at");
            Timestamp openedAt = row.getTimestamp("opened_at");
            return new CashRegisterDetails(
                    row.getInt("id"),
                    row.getInt("branch_id"),
                    row.getInt("user_id"),
                    row.getString("cashier_name"),
                    row.getInt("staff_shift_id"),
                    row.getString("staff_shift_name"),
                    row.getObject("start_time", LocalTime.class),
                    row.getObject("end_time", LocalTime.class),
                    openedAt.toInstant(),
                    row.getBigDecimal("opening_amount"),
                    CashRegisterStatus.valueOf(row.getString("status")),
                    closedAt == null ? null : closedAt.toInstant(),
                    row.getObject("closed_by", Integer.class),
                    row.getBigDecimal("expected_cash"),
                    row.getBigDecimal("declared_cash"),
                    row.getBigDecimal("difference"),
                    row.getString("closing_comment"),
                    List.of());
        }
    };

    private static final RowMapper<CashPaymentMethodSummary> CASH_METHOD_SUMMARY_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public CashPaymentMethodSummary mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new CashPaymentMethodSummary(row.getString("code"), row.getString("name"),
                    row.getBoolean("is_cash"), row.getBigDecimal("payment_amount"),
                    row.getBigDecimal("refund_amount"));
        }
    };

    private static final RowMapper<CashRegisterReopeningRow> CASH_REGISTER_REOPENING_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public CashRegisterReopeningRow mapRow(ResultSet row, int rowNumber) throws SQLException {
            Timestamp reopenedAt = row.getTimestamp("reopened_at");
            CashRegisterReopeningDetails details = new CashRegisterReopeningDetails(row.getInt("id"),
                    row.getInt("manager_id"), row.getString("manager_name"), reopenedAt.toInstant(),
                    row.getString("reason"), row.getBigDecimal("previous_difference"));
            return new CashRegisterReopeningRow(row.getInt("cash_register_shift_id"), details);
        }
    };

    private static final RowMapper<StaffShiftDetails> STAFF_SHIFT_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public StaffShiftDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new StaffShiftDetails(row.getInt("id"), row.getString("name"),
                    row.getObject("start_time", LocalTime.class), row.getObject("end_time", LocalTime.class));
        }
    };

    /** Associates a register identifier with one reopening projection. */
    private record CashRegisterReopeningRow(int registerId, CashRegisterReopeningDetails details) {
    }

    /** Returns the first row as an optional result. */
    private Optional<CashRegisterDetails> firstOrEmpty(List<CashRegisterDetails> matches) {
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }
}