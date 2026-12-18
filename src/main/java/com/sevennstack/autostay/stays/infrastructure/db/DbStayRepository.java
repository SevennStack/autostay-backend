package com.sevennstack.autostay.stays.infrastructure.db;

import com.sevennstack.autostay.stays.domain.dto.StayCheckoutTarget;
import com.sevennstack.autostay.stays.domain.enums.StayStatus;
import com.sevennstack.autostay.stays.domain.repository.StayRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.stereotype.Repository;

/** Persists check-in records with historical pricing references and checkout completion. */
@Repository
public class DbStayRepository implements StayRepository {
    private static final RowMapper<StayCheckoutTarget> CHECKOUT_TARGET_MAPPER = new RowMapper<>() {
        /** Maps stay lifecycle and branch data for checkout coordination. */
        @Override
        public StayCheckoutTarget mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new StayCheckoutTarget(row.getInt("stay_id"), row.getInt("room_id"),
                    row.getInt("branch_id"), row.getObject("reservation_id", Integer.class),
                    StayStatus.valueOf(row.getString("status")));
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the stay repository.
     *
     * @param jdbcTemplate database access helper
     */
    public DbStayRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Inserts an active stay and returns its generated identifier.
     *
     * @param roomId occupied room identifier
     * @param customerId resolved customer identifier
     * @param stayShiftId purchased stay shift
     * @param reservationId reservation being fulfilled, or null for a direct check-in
     * @param checkInUserId authenticated receptionist identifier
     * @param checkInAt server-generated check-in instant
     * @param scheduledEndAt scheduled end instant
     * @param rateId effective base-rate identifier
     * @param overtimeRateId effective overtime-rate identifier
     * @param surchargePercentage captured weekday surcharge
     * @return created stay identifier
     */
    @Override
    public int create(int roomId, int customerId, int stayShiftId, Integer reservationId, int checkInUserId,
            Instant checkInAt, Instant scheduledEndAt, int rateId, int overtimeRateId,
            BigDecimal surchargePercentage) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO stay (room_id, customer_id, stay_shift_id, reservation_id, check_in_user_id, check_in_at,
                    scheduled_end_at, rate_id, overtime_rate_id, surcharge_percentage)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, Integer.class, roomId, customerId, stayShiftId,
                new SqlParameterValue(Types.INTEGER, reservationId), checkInUserId,
                Timestamp.from(checkInAt), Timestamp.from(scheduledEndAt), rateId, overtimeRateId,
                surchargePercentage);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<StayCheckoutTarget> findForCheckoutForUpdate(int stayId) {
        List<StayCheckoutTarget> stays = jdbcTemplate.query("""
                SELECT s.id AS stay_id, s.room_id, r.branch_id, s.reservation_id, s.status
                FROM stay s JOIN room r ON r.id = s.room_id
                WHERE s.id = ?
                FOR UPDATE OF s
                """, CHECKOUT_TARGET_MAPPER, stayId);
        if (stays.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stays.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public Optional<StayCheckoutTarget> findForCheckout(int stayId) {
        List<StayCheckoutTarget> stays = jdbcTemplate.query("""
                SELECT s.id AS stay_id, s.room_id, r.branch_id, s.reservation_id, s.status
                FROM stay s JOIN room r ON r.id = s.room_id
                WHERE s.id = ?
                """, CHECKOUT_TARGET_MAPPER, stayId);
        if (stays.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stays.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    public boolean completeCheckout(int stayId, int userId, Instant checkOutAt) {
        return jdbcTemplate.update("""
                UPDATE stay SET status = 'COMPLETED', check_out_user_id = ?, check_out_at = ?
                WHERE id = ? AND status = 'ACTIVE'
                """, userId, Timestamp.from(checkOutAt), stayId) == 1;
    }
}