package com.sevennstack.autostay.reservations.infrastructure.db;

import com.sevennstack.autostay.reservations.domain.dto.ReservationCommand;
import com.sevennstack.autostay.reservations.domain.dto.ReservationDetails;
import com.sevennstack.autostay.reservations.domain.dto.ReservationQuery;
import com.sevennstack.autostay.reservations.domain.enums.ReservationStatus;
import com.sevennstack.autostay.reservations.domain.repository.ReservationRepository;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Persists reservations and reads branch-scoped reservation projections. */
@Repository
public class DbReservationRepository implements ReservationRepository {
    private static final String SELECT_DETAILS = """
            SELECT r.id, rm.branch_id, r.room_id, rm.number AS room_number, rt.name AS room_type,
                r.customer_id, c.license_plate, c.anonymous_code,
                r.stay_shift_id, ss.code AS stay_shift_code, r.user_id, r.created_at,
                r.expected_arrival_at, r.estimated_amount, r.deposit_percentage, r.deposit_amount,
                r.status, r.deposit_retained, r.closed_at
            FROM reservation r
            JOIN room rm ON rm.id = r.room_id
            JOIN room_type rt ON rt.id = rm.room_type_id
            JOIN customer c ON c.id = r.customer_id
            JOIN stay_shift ss ON ss.id = r.stay_shift_id
            """;

    private static final RowMapper<ReservationDetails> RESERVATION_MAPPER = new RowMapper<>() {
        /** {@inheritDoc} */
        @Override
        public ReservationDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            Timestamp closedAt = row.getTimestamp("closed_at");
            return new ReservationDetails(row.getInt("id"), row.getInt("branch_id"),
                    row.getInt("room_id"), row.getString("room_number"), row.getString("room_type"),
                    row.getInt("customer_id"), row.getString("license_plate"), row.getString("anonymous_code"),
                    row.getInt("stay_shift_id"), row.getString("stay_shift_code"), row.getInt("user_id"),
                    row.getTimestamp("created_at").toInstant(), row.getTimestamp("expected_arrival_at").toInstant(),
                    row.getBigDecimal("estimated_amount"), row.getBigDecimal("deposit_percentage"),
                    row.getBigDecimal("deposit_amount"), ReservationStatus.valueOf(row.getString("status")),
                    row.getBoolean("deposit_retained"), closedAt == null ? null : closedAt.toInstant(), null);
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the reservation repository.
     *
     * @param jdbcTemplate database access helper
     */
    public DbReservationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public int create(ReservationCommand command, int customerId, int userId, BigDecimal estimatedAmount,
            BigDecimal depositPercentage, BigDecimal depositAmount, Instant createdAt) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO reservation (room_id, customer_id, stay_shift_id, user_id, created_at,
                    expected_arrival_at, estimated_amount, deposit_percentage, deposit_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Integer.class, command.roomId(), customerId, command.stayShiftId(), userId,
                Timestamp.from(createdAt), Timestamp.from(command.expectedArrivalAt()), estimatedAmount,
                depositPercentage, depositAmount);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ReservationDetails> findById(int id) {
        List<ReservationDetails> matches = jdbcTemplate.query(SELECT_DETAILS + " WHERE r.id = ?",
                RESERVATION_MAPPER, id);
        return firstOrEmpty(matches);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ReservationDetails> findByIdForUpdate(int id) {
        List<ReservationDetails> matches = jdbcTemplate.query(SELECT_DETAILS
                + " WHERE r.id = ? FOR UPDATE OF r", RESERVATION_MAPPER, id);
        return firstOrEmpty(matches);
    }

    /** {@inheritDoc} */
    @Override
    public boolean cancel(int id, boolean depositRetained, Instant closedAt) {
        int updated = jdbcTemplate.update("""
                UPDATE reservation
                SET status = 'CANCELLED', deposit_retained = ?, closed_at = ?
                WHERE id = ? AND status = 'PENDING'
                """, depositRetained, Timestamp.from(closedAt), id);
        return updated == 1;
    }

    /** {@inheritDoc} */
    @Override
    public boolean fulfill(int id, Instant closedAt) {
        int updated = jdbcTemplate.update("""
                UPDATE reservation
                SET status = 'FULFILLED', closed_at = ?
                WHERE id = ? AND status = 'PENDING'
                """, Timestamp.from(closedAt), id);
        return updated == 1;
    }

    /** {@inheritDoc} */
    @Override
    public List<Integer> findExpiredPendingIds(Instant expectedArrivalCutoff, int limit) {
        return jdbcTemplate.queryForList("""
                SELECT id
                FROM reservation
                WHERE status = 'PENDING' AND expected_arrival_at <= ?
                ORDER BY expected_arrival_at, id
                LIMIT ?
                """, Integer.class, Timestamp.from(expectedArrivalCutoff), limit);
    }

    /** {@inheritDoc} */
    @Override
    public boolean markNoShow(int id, boolean depositRetained, Instant closedAt) {
        int updated = jdbcTemplate.update("""
                UPDATE reservation
                SET status = 'NO_SHOW', deposit_retained = ?, closed_at = ?
                WHERE id = ? AND status = 'PENDING'
                """, depositRetained, Timestamp.from(closedAt), id);
        return updated == 1;
    }

    /** {@inheritDoc} */
    @Override
    public PageResult<ReservationDetails> findByBranch(int branchId, ReservationQuery query) {
        StringBuilder where = new StringBuilder(" WHERE rm.branch_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        if (query.status() != null) {
            where.append(" AND r.status = ?");
            parameters.add(query.status().name());
        }

        long total = jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM reservation r JOIN room rm ON rm.id = r.room_id
                """ + where, Long.class, parameters.toArray());
        parameters.add(query.size());
        parameters.add(query.offset());
        List<ReservationDetails> content = jdbcTemplate.query(SELECT_DETAILS + where
                        + " ORDER BY r.expected_arrival_at, r.id LIMIT ? OFFSET ?",
                RESERVATION_MAPPER, parameters.toArray());
        return new PageResult<>(content, query.page(), query.size(), total);
    }

    /** Returns the first row as an optional result. */
    private Optional<ReservationDetails> firstOrEmpty(List<ReservationDetails> matches) {
        if (matches.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(matches.getFirst());
    }
}