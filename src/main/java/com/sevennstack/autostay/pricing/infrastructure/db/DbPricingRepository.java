package com.sevennstack.autostay.pricing.infrastructure.db;

import com.sevennstack.autostay.pricing.domain.dto.PricingChanges;
import com.sevennstack.autostay.pricing.domain.dto.PricingOvertimeRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingRate;
import com.sevennstack.autostay.pricing.domain.dto.PricingSurchargeDay;
import com.sevennstack.autostay.pricing.domain.dto.PricingStayShift;
import com.sevennstack.autostay.pricing.domain.dto.StayPricingConfiguration;
import com.sevennstack.autostay.pricing.domain.repository.PricingRepository;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Reads and writes pricing configuration using JDBC. */
@Repository
public class DbPricingRepository implements PricingRepository {
    private static final List<String> DAY_NAMES = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo");
    private static final RowMapper<PricingStayShift> SHIFT_MAPPER = DbPricingRepository::mapStayShift;
    private static final RowMapper<PricingRate> RATE_MAPPER = DbPricingRepository::mapRate;
    private static final RowMapper<PricingOvertimeRate> OVERTIME_MAPPER = DbPricingRepository::mapOvertimeRate;
    private static final RowMapper<PricingSurchargeDay> SURCHARGE_MAPPER = DbPricingRepository::mapSurchargeDay;
    private static final RowMapper<RateVersion> RATE_VERSION_MAPPER = DbPricingRepository::mapRateVersion;
    private static final RowMapper<OvertimeVersion> OVERTIME_VERSION_MAPPER = DbPricingRepository::mapOvertimeVersion;

    private final JdbcTemplate jdbcTemplate;

    /** Creates the repository with the configured JDBC template.
     *
     * @param jdbcTemplate database access helper
     */
    public DbPricingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Loads the shift, effective rates, and surcharge needed for a quote.
     *
     * @param roomTypeId room type identifier
     * @param stayShiftId stay shift identifier
     * @param pricingDate date used to select effective rates
     * @param isoDay check-in weekday using ISO numbering
     * @return the complete configuration, or empty when a value is missing
     */
    @Override
    public Optional<StayPricingConfiguration> findConfiguration(
            int roomTypeId, int stayShiftId, LocalDate pricingDate, int isoDay) {
        // Load each configuration value independently from its source table.
        Optional<PricingStayShift> shift = findShift(stayShiftId);
        Optional<RateVersion> rate = findCurrentRate(roomTypeId, stayShiftId, pricingDate);
        Optional<OvertimeVersion> overtime = findCurrentOvertimeRate(roomTypeId, pricingDate);
        List<PricingSurchargeDay> surchargeDays = jdbcTemplate.query(
                "SELECT iso_day, name, percentage FROM surcharge_day WHERE iso_day = ?", SURCHARGE_MAPPER, isoDay);
        Optional<PricingSurchargeDay> surcharge = firstOrEmpty(surchargeDays);

        if (shift.isEmpty() || rate.isEmpty() || overtime.isEmpty() || surcharge.isEmpty()) {
            return Optional.empty();
        }

        // Combine the resolved values into the configuration consumed by the use case.
        PricingStayShift configuredShift = shift.get();
        RateVersion configuredRate = rate.get();
        OvertimeVersion configuredOvertime = overtime.get();
        PricingSurchargeDay configuredSurcharge = surcharge.get();
        return Optional.of(new StayPricingConfiguration(configuredRate.id(), configuredOvertime.id(),
                configuredShift.duration(), configuredRate.amount(), configuredOvertime.hourlyAmount(),
                configuredSurcharge.percentage(),
                configuredShift.startTime(), configuredShift.endTime()));
    }

    /** Returns all configured shifts ordered by identifier. */
    @Override
    public List<PricingStayShift> findShifts() {
        return jdbcTemplate.query("SELECT id, code, name, duration_minutes, start_time, end_time "
                + "FROM stay_shift ORDER BY id", SHIFT_MAPPER);
    }

    /** Finds base rates effective on the requested date.
     *
     * @param asOfDate date used to filter effective rates
     * @return effective rates by room type and shift
     */
    @Override
    public List<PricingRate> findRates(LocalDate asOfDate) {
        List<PricingRate> rates = jdbcTemplate.query("""
                SELECT room_type_id, stay_shift_id, amount, valid_from
                FROM rate
                WHERE valid_from <= ? AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY room_type_id, stay_shift_id, valid_from DESC
                """, RATE_MAPPER, asOfDate, asOfDate);
        // Reject multiple active versions for the same room-type/shift pair.
        rejectOverlappingBaseRates(rates);
        return rates;
    }

    /** Finds overtime rates effective on the requested date.
     *
     * @param asOfDate date used to filter effective rates
     * @return effective overtime rates by room type
     */
    @Override
    public List<PricingOvertimeRate> findOvertimeRates(LocalDate asOfDate) {
        List<PricingOvertimeRate> rates = jdbcTemplate.query("""
                SELECT room_type_id, hourly_amount, valid_from
                FROM overtime_rate
                WHERE valid_from <= ? AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY room_type_id, valid_from DESC
                """, OVERTIME_MAPPER, asOfDate, asOfDate);
        // Reject multiple active versions for the same room type.
        rejectOverlappingOvertimeRates(rates);
        return rates;
    }

    /** Returns configured weekday surcharges ordered by ISO day. */
    @Override
    public List<PricingSurchargeDay> findSurchargeDays() {
        return jdbcTemplate.query("SELECT iso_day, name, percentage FROM surcharge_day ORDER BY iso_day",
                SURCHARGE_MAPPER);
    }

    /** Saves new rates and surcharge percentages.
     *
     * @param changes values to persist
     * @param effectiveFrom first date on which the new rates apply
     */
    @Override
    public void save(PricingChanges changes, LocalDate effectiveFrom) {
        // Serialize catalog writes, including first inserts and same-day replacements.
        // The use case holds these locks until all categories are committed together.
        jdbcTemplate.queryForList("SELECT id FROM stay_shift ORDER BY id FOR UPDATE", Integer.class);
        // Save each category using its own versioning rules.
        for (PricingChanges.RateChange rate : changes.rates()) {
            saveRate(rate, effectiveFrom);
        }
        for (PricingChanges.OvertimeRateChange rate : changes.overtime()) {
            saveOvertimeRate(rate, effectiveFrom);
        }
        for (PricingChanges.SurchargeChange surcharge : changes.surchargeDays()) {
            saveSurcharge(surcharge);
        }
    }

    /** Finds the base rate effective for one room type and shift.
     *
     * @param roomTypeId room type identifier
     * @param stayShiftId stay shift identifier
     * @param pricingDate date used to select the effective rate
     * @return the matching rate, or empty when none is configured
     */
    private Optional<RateVersion> findCurrentRate(int roomTypeId, int stayShiftId, LocalDate pricingDate) {
        List<RateVersion> rates = jdbcTemplate.query("""
                SELECT id, amount, valid_from
                FROM rate
                WHERE room_type_id = ? AND stay_shift_id = ? AND valid_from <= ?
                    AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY valid_from DESC
                """, RATE_VERSION_MAPPER, roomTypeId, stayShiftId, pricingDate, pricingDate);
        // A quote must not silently choose between overlapping active versions.
        if (rates.size() > 1) throw new ConflictException("overlapping_rate_period");
        return firstOrEmpty(rates);
    }

    /** Finds the overtime rate effective for one room type.
     *
     * @param roomTypeId room type identifier
     * @param pricingDate date used to select the effective rate
     * @return the matching rate, or empty when none is configured
     */
    private Optional<OvertimeVersion> findCurrentOvertimeRate(int roomTypeId, LocalDate pricingDate) {
        List<OvertimeVersion> rates = jdbcTemplate.query("""
                SELECT id, hourly_amount, valid_from
                FROM overtime_rate
                WHERE room_type_id = ? AND valid_from <= ?
                    AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY valid_from DESC
                """, OVERTIME_VERSION_MAPPER, roomTypeId, pricingDate, pricingDate);
        // A quote must not silently choose between overlapping active versions.
        if (rates.size() > 1) throw new ConflictException("overlapping_rate_period");
        return firstOrEmpty(rates);
    }

    /** Saves a base rate while retaining its previous effective period.
     *
     * @param change new base rate
     * @param effectiveFrom first date on which the new rate applies
     */
    private void saveRate(PricingChanges.RateChange change, LocalDate effectiveFrom) {
        List<RateVersion> versions = jdbcTemplate.query("""
                SELECT id, amount, valid_from FROM rate
                WHERE room_type_id = ? AND stay_shift_id = ? AND valid_from <= ?
                    AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY valid_from DESC FOR UPDATE
                """, RATE_VERSION_MAPPER, change.roomTypeId(), change.stayShiftId(), effectiveFrom, effectiveFrom);
        if (versions.size() > 1) throw new ConflictException("overlapping_rate_period");
        if (versions.isEmpty()) {
            // Create the first version when no rate is currently effective.
            jdbcTemplate.update("INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from) VALUES (?, ?, ?, ?)",
                    change.roomTypeId(), change.stayShiftId(), change.amount(), effectiveFrom);
            return;
        }

        RateVersion current = versions.getFirst();
        // Avoid creating a version when the amount has not changed.
        if (current.amount().compareTo(change.amount()) == 0) return;
        if (current.validFrom().equals(effectiveFrom)) {
            jdbcTemplate.update("UPDATE rate SET amount = ? WHERE id = ?", change.amount(), current.id());
            return;
        }

        // Close the previous period before inserting the new rate version.
        jdbcTemplate.update("UPDATE rate SET valid_until = ? WHERE id = ?", effectiveFrom.minusDays(1), current.id());
        jdbcTemplate.update("INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from) VALUES (?, ?, ?, ?)",
                change.roomTypeId(), change.stayShiftId(), change.amount(), effectiveFrom);
    }

    /** Saves an overtime rate while retaining its previous effective period.
     *
     * @param change new overtime rate
     * @param effectiveFrom first date on which the new rate applies
     */
    private void saveOvertimeRate(PricingChanges.OvertimeRateChange change, LocalDate effectiveFrom) {
        List<OvertimeVersion> versions = jdbcTemplate.query("""
                SELECT id, hourly_amount, valid_from FROM overtime_rate
                WHERE room_type_id = ? AND valid_from <= ? AND (valid_until IS NULL OR valid_until >= ?)
                ORDER BY valid_from DESC FOR UPDATE
                """, OVERTIME_VERSION_MAPPER, change.roomTypeId(), effectiveFrom, effectiveFrom);
        if (versions.size() > 1) throw new ConflictException("overlapping_rate_period");
        if (versions.isEmpty()) {
            // Create the first version when no rate is currently effective.
            jdbcTemplate.update("INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from) VALUES (?, ?, ?)",
                    change.roomTypeId(), change.hourlyAmount(), effectiveFrom);
            return;
        }

        OvertimeVersion current = versions.getFirst();
        // Avoid creating a version when the amount has not changed.
        if (current.hourlyAmount().compareTo(change.hourlyAmount()) == 0) return;
        if (current.validFrom().equals(effectiveFrom)) {
            jdbcTemplate.update("UPDATE overtime_rate SET hourly_amount = ? WHERE id = ?",
                    change.hourlyAmount(), current.id());
            return;
        }

        // Close the previous period before inserting the new overtime rate.
        jdbcTemplate.update("UPDATE overtime_rate SET valid_until = ? WHERE id = ?",
                effectiveFrom.minusDays(1), current.id());
        jdbcTemplate.update("INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from) VALUES (?, ?, ?)",
                change.roomTypeId(), change.hourlyAmount(), effectiveFrom);
    }

    /** Updates a weekday surcharge or inserts it when missing.
     *
     * @param change weekday and surcharge percentage to save
     */
    private void saveSurcharge(PricingChanges.SurchargeChange change) {
        int updated = jdbcTemplate.update("UPDATE surcharge_day SET percentage = ? WHERE iso_day = ?",
                change.percentage(), change.isoDay());
        if (updated == 0) {
            // Derive the display name from the ISO weekday when inserting a new row.
            jdbcTemplate.update("INSERT INTO surcharge_day (iso_day, name, percentage) VALUES (?, ?, ?)",
                    change.isoDay(), DAY_NAMES.get(change.isoDay() - 1), change.percentage());
        }
    }

    /** Finds a shift by its identifier.
     *
     * @param stayShiftId shift identifier to find
     * @return the matching shift, or empty when it does not exist
     */
    private Optional<PricingStayShift> findShift(int stayShiftId) {
        List<PricingStayShift> shifts = findShifts();
        for (PricingStayShift shift : shifts) {
            if (shift.id() == stayShiftId) {
                return Optional.of(shift);
            }
        }
        return Optional.empty();
    }

    /** Rejects multiple effective base rates for the same room-type/shift pair.
     *
     * @param rates effective rates to check
     */
    private void rejectOverlappingBaseRates(List<PricingRate> rates) {
        Set<String> keys = new HashSet<>();
        for (PricingRate rate : rates) {
            String key = rate.roomTypeId() + ":" + rate.stayShiftId();
            if (!keys.add(key)) {
                throw new ConflictException("overlapping_rate_period");
            }
        }
    }

    /** Rejects multiple effective overtime rates for the same room type.
     *
     * @param rates effective rates to check
     */
    private void rejectOverlappingOvertimeRates(List<PricingOvertimeRate> rates) {
        Set<Integer> roomTypeIds = new HashSet<>();
        for (PricingOvertimeRate rate : rates) {
            if (!roomTypeIds.add(rate.roomTypeId())) {
                throw new ConflictException("overlapping_rate_period");
            }
        }
    }

    /** Returns the first query result, if present.
     *
     * @param values query results
     * @param <T> result type
     * @return first result or empty
     */
    private <T> Optional<T> firstOrEmpty(List<T> values) {
        if (values.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(values.getFirst());
    }

    /** Resolves a shift duration from a fixed length or overnight time range.
     *
     * @param row database row containing shift duration data
     * @return resolved shift duration
     * @throws SQLException when a shift value cannot be read
     */
    private static Duration shiftDuration(ResultSet row) throws SQLException {
        Integer minutes = row.getObject("duration_minutes", Integer.class);
        if (minutes != null) return Duration.ofMinutes(minutes);

        java.sql.Time startTime = row.getTime("start_time");
        java.sql.Time endTime = row.getTime("end_time");
        LocalTime start = startTime.toLocalTime();
        LocalTime end = endTime.toLocalTime();
        if (start.equals(end)) {
            throw new ConflictException("invalid_stay_shift");
        }

        Duration duration = Duration.between(start, end);
        return duration.isNegative() ? duration.plusDays(1) : duration;
    }

    /** Maps a database row to a stay shift.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped stay shift
     * @throws SQLException when a column cannot be read
     */
    private static PricingStayShift mapStayShift(ResultSet row, int rowNumber) throws SQLException {
        int id = row.getInt("id");
        String code = row.getString("code");
        String name = row.getString("name");
        Duration duration = shiftDuration(row);
        return new PricingStayShift(id, code, name, duration,
                row.getObject("start_time", LocalTime.class), row.getObject("end_time", LocalTime.class));
    }

    /** Maps a database row to a base rate.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped base rate
     * @throws SQLException when a column cannot be read
     */
    private static PricingRate mapRate(ResultSet row, int rowNumber) throws SQLException {
        int roomTypeId = row.getInt("room_type_id");
        int stayShiftId = row.getInt("stay_shift_id");
        BigDecimal amount = row.getBigDecimal("amount");
        LocalDate validFrom = row.getObject("valid_from", LocalDate.class);
        return new PricingRate(roomTypeId, stayShiftId, amount, validFrom);
    }

    /** Maps a database row to an overtime rate.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped overtime rate
     * @throws SQLException when a column cannot be read
     */
    private static PricingOvertimeRate mapOvertimeRate(ResultSet row, int rowNumber) throws SQLException {
        int roomTypeId = row.getInt("room_type_id");
        BigDecimal hourlyAmount = row.getBigDecimal("hourly_amount");
        LocalDate validFrom = row.getObject("valid_from", LocalDate.class);
        return new PricingOvertimeRate(roomTypeId, hourlyAmount, validFrom);
    }

    /** Maps a database row to a weekday surcharge.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped surcharge
     * @throws SQLException when a column cannot be read
     */
    private static PricingSurchargeDay mapSurchargeDay(ResultSet row, int rowNumber) throws SQLException {
        int isoDay = row.getInt("iso_day");
        String name = row.getString("name");
        BigDecimal percentage = row.getBigDecimal("percentage");
        return new PricingSurchargeDay(isoDay, name, percentage);
    }

    /** Maps a database row to a base-rate version used during updates.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped rate version
     * @throws SQLException when a column cannot be read
     */
    private static RateVersion mapRateVersion(ResultSet row, int rowNumber) throws SQLException {
        int id = row.getInt("id");
        BigDecimal amount = row.getBigDecimal("amount");
        LocalDate validFrom = row.getObject("valid_from", LocalDate.class);
        return new RateVersion(id, amount, validFrom);
    }

    /** Maps a database row to an overtime-rate version used during updates.
     *
     * @param row database row
     * @param rowNumber result row index
     * @return mapped overtime-rate version
     * @throws SQLException when a column cannot be read
     */
    private static OvertimeVersion mapOvertimeVersion(ResultSet row, int rowNumber) throws SQLException {
        int id = row.getInt("id");
        BigDecimal hourlyAmount = row.getBigDecimal("hourly_amount");
        LocalDate validFrom = row.getObject("valid_from", LocalDate.class);
        return new OvertimeVersion(id, hourlyAmount, validFrom);
    }

    /** Holds the fields needed to version a base rate. */
    private record RateVersion(int id, BigDecimal amount, LocalDate validFrom) {
    }

    /** Holds the fields needed to version an overtime rate. */
    private record OvertimeVersion(int id, BigDecimal hourlyAmount, LocalDate validFrom) {
    }

}
