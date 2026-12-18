-- Room cleaning tasks.
CREATE TABLE cleaning_task (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    stay_id INT UNIQUE REFERENCES stay (id), -- one task per check-out
    housekeeper_id INT REFERENCES user_account (id),
    assigned_by INT REFERENCES user_account (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    assigned_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ, -- when the room is confirmed as ready
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    notes VARCHAR(300),
    -- Once assigned, a task must have a housekeeper
    CHECK (status IN ('PENDING', 'CANCELLED') OR housekeeper_id IS NOT NULL),
    CHECK (status <> 'COMPLETED' OR (started_at IS NOT NULL AND completed_at IS NOT NULL)),
    CHECK (completed_at IS NULL OR completed_at >= started_at)
);

-- A room can have only one open cleaning task at a time.
CREATE UNIQUE INDEX uq_cleaning_task_open_room ON cleaning_task (room_id)
    WHERE status IN ('PENDING', 'ASSIGNED', 'IN_PROGRESS');
CREATE INDEX idx_cleaning_task_room ON cleaning_task (room_id);
-- "My tasks" screen for each housekeeper.
CREATE INDEX idx_cleaning_task_housekeeper_status ON cleaning_task (housekeeper_id, status);
CREATE INDEX idx_cleaning_task_assigned_by ON cleaning_task (assigned_by);
-- Average cleaning time report.
CREATE INDEX idx_cleaning_task_completed_at ON cleaning_task (completed_at);

-- Faults reported in a room.
CREATE TABLE fault_report (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id INT NOT NULL REFERENCES room (id),
    reported_by INT NOT NULL REFERENCES user_account (id),
    reported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    description VARCHAR(500) NOT NULL,
    priority VARCHAR(6) NOT NULL DEFAULT 'MEDIUM' CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    status VARCHAR(15) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'IN_REPAIR', 'RESOLVED')),
    resolved_by INT REFERENCES user_account (id),
    resolved_at TIMESTAMPTZ,
    resolution_notes VARCHAR(500),
    CHECK (status <> 'RESOLVED' OR resolved_at IS NOT NULL)
);

CREATE INDEX idx_fault_report_room_status ON fault_report (room_id, status);
CREATE INDEX idx_fault_report_reported_by ON fault_report (reported_by);
CREATE INDEX idx_fault_report_resolved_by ON fault_report (resolved_by);
