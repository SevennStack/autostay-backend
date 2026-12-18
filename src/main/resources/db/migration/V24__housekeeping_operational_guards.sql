-- The room lock serializes application reporting; retain a database invariant too.
CREATE UNIQUE INDEX uq_fault_report_unresolved_room ON fault_report (room_id)
    WHERE status IN ('OPEN', 'IN_REPAIR');

-- Branch/date queries for supervisors and housekeepers use room scope plus stable ids.
CREATE INDEX idx_cleaning_task_created_id ON cleaning_task (created_at, id);
CREATE INDEX idx_fault_report_reported_id ON fault_report (reported_at, id);

-- Recover unfinished cleaning from checkout records created before task creation was integrated.
-- Historical completed/voided tasks are preserved; no duplicate task or open room task is generated.
INSERT INTO cleaning_task (room_id, stay_id, created_at, notes)
SELECT latest.room_id, latest.id, latest.check_out_at, 'Pending cleaning recovered during housekeeping rollout'
FROM (
    SELECT DISTINCT ON (s.room_id) s.id, s.room_id, s.check_out_at
    FROM stay s JOIN room r ON r.id = s.room_id
    WHERE s.status = 'COMPLETED' AND r.status IN ('CLEANING', 'MAINTENANCE')
    ORDER BY s.room_id, s.check_out_at DESC, s.id DESC
) latest
WHERE NOT EXISTS (SELECT 1 FROM cleaning_task t WHERE t.stay_id = latest.id)
  AND NOT EXISTS (SELECT 1 FROM cleaning_task t WHERE t.room_id = latest.room_id
      AND t.status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS'));
