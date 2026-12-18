package com.sevennstack.autostay.housekeeping.infrastructure.db;

import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportDetails;
import com.sevennstack.autostay.housekeeping.domain.dto.FaultReportQuery;
import com.sevennstack.autostay.housekeeping.domain.entity.FaultReport;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultPriority;
import com.sevennstack.autostay.housekeeping.domain.enums.FaultStatus;
import com.sevennstack.autostay.housekeeping.domain.repository.FaultReportRepository;
import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DbFaultReportRepository implements FaultReportRepository {
    private static final String FROM = " FROM fault_report f JOIN room r ON r.id = f.room_id JOIN user_account u ON u.id = f.reported_by";
    private static final String SELECT = "SELECT f.*, r.branch_id, r.number AS room_number, r.status AS room_status, u.full_name AS reporter_name";
    private final JdbcTemplate jdbcTemplate;

    public DbFaultReportRepository(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    @Override
    public Optional<FaultReport> findById(int id, boolean lock) {
        return jdbcTemplate.query("SELECT * FROM fault_report WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
                (row, index) -> report(row), id).stream().findFirst();
    }

    @Override
    public FaultReportDetails details(int id) {
        return jdbcTemplate.queryForObject(SELECT + FROM + " WHERE f.id = ?", (row, index) -> details(row), id);
    }

    @Override
    public PageResult<FaultReportDetails> search(int branchId, Integer reporterId, FaultReportQuery query) {
        String where = " WHERE r.branch_id = ?";
        List<Object> parameters = new ArrayList<>();
        parameters.add(branchId);
        if (reporterId != null) { where += " AND f.reported_by = ?"; parameters.add(reporterId); }
        if (query.roomId() != null) { where += " AND f.room_id = ?"; parameters.add(query.roomId()); }
        if (query.status() != null) { where += " AND f.status = ?"; parameters.add(query.status().name()); }
        if (query.priority() != null) { where += " AND f.priority = ?"; parameters.add(query.priority().name()); }
        if (query.page().q() != null) {
            where += " AND (f.description ILIKE ? ESCAPE '!' OR r.number ILIKE ? ESCAPE '!')";
            String like = "%" + query.page().q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            parameters.add(like);
            parameters.add(like);
        }
        long total = jdbcTemplate.queryForObject("SELECT count(*)" + FROM + where, Long.class, parameters.toArray());
        String column = switch (query.page().sort()) {
            case "id" -> "f.id";
            case "reportedAt" -> "f.reported_at";
            case "roomNumber" -> "r.number";
            case "status" -> "f.status";
            case "priority" -> "CASE f.priority WHEN 'HIGH' THEN 3 WHEN 'MEDIUM' THEN 2 ELSE 1 END";
            default -> throw new IllegalArgumentException("Unsupported fault sort");
        };
        String direction = query.page().direction().name();
        String order = " ORDER BY " + column + " " + direction + (column.equals("f.id") ? "" : ", f.id " + direction);
        parameters.add(query.page().size());
        parameters.add(query.page().offset());
        var content = jdbcTemplate.query(SELECT + FROM + where + order + " LIMIT ? OFFSET ?", (row, index) -> details(row), parameters.toArray());
        return new PageResult<>(content, query.page().page(), query.page().size(), total);
    }

    @Override
    public boolean hasUnresolved(int roomId) {
        return jdbcTemplate.queryForObject("SELECT EXISTS (SELECT 1 FROM fault_report WHERE room_id = ? AND status <> 'RESOLVED')", Boolean.class, roomId);
    }

    @Override
    public int create(int roomId, int reportedBy, String description, FaultPriority priority, Instant now) {
        try {
            return jdbcTemplate.queryForObject("""
                    INSERT INTO fault_report (room_id, reported_by, description, priority, reported_at)
                    VALUES (?, ?, ?, ?, ?) RETURNING id
                    """, Integer.class, roomId, reportedBy, description, priority.name(), Timestamp.from(now));
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("fault_already_open");
        }
    }

    @Override
    public void save(FaultReport report) {
        jdbcTemplate.update("UPDATE fault_report SET status = ?, resolved_by = ?, resolved_at = ?, resolution_notes = ? WHERE id = ?",
                report.getStatus().name(), report.getResolvedBy(), report.getResolvedAt() == null ? null : Timestamp.from(report.getResolvedAt()),
                report.getResolutionNotes(), report.getId());
    }

    @Override
    public void resolveForRoom(int roomId, int resolvedBy, Instant now) {
        jdbcTemplate.update("""
                UPDATE fault_report SET status = 'RESOLVED', resolved_by = ?, resolved_at = ?,
                    resolution_notes = 'Repair confirmed through administrator maintenance endpoint'
                WHERE room_id = ? AND status <> 'RESOLVED'
                """, resolvedBy, Timestamp.from(now), roomId);
    }

    private FaultReportDetails details(ResultSet row) throws SQLException {
        return new FaultReportDetails(report(row), row.getInt("branch_id"), row.getString("room_number"),
                RoomStatus.valueOf(row.getString("room_status")), row.getString("reporter_name"));
    }

    private FaultReport report(ResultSet row) throws SQLException {
        var resolved = row.getTimestamp("resolved_at");
        return new FaultReport(row.getInt("id"), row.getInt("room_id"), row.getInt("reported_by"),
                row.getTimestamp("reported_at").toInstant(), row.getString("description"),
                FaultPriority.valueOf(row.getString("priority")), FaultStatus.valueOf(row.getString("status")),
                row.getObject("resolved_by", Integer.class), resolved == null ? null : resolved.toInstant(), row.getString("resolution_notes"));
    }
}
