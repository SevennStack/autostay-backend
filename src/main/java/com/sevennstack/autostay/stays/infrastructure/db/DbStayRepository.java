package com.sevennstack.autostay.stays.infrastructure.db;

import com.sevennstack.autostay.stays.domain.repository.StayRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.stereotype.Repository;

/** Persists check-in records with their historical pricing references. */
@Repository
public class DbStayRepository implements StayRepository {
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
}