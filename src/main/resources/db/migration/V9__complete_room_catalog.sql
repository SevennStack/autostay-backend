-- Complete the catalog required by HU-01-02 without rewriting the DBA migrations.
INSERT INTO room_type (name, description) VALUES
    ('Estándar', 'Cama matrimonial y garaje privado'),
    ('Jacuzzi', 'Estándar más jacuzzi'),
    ('Suite', 'Jacuzzi más sala y pasaplatos ampliado')
ON CONFLICT (name) DO NOTHING;

ALTER TABLE room ADD COLUMN maintenance_note VARCHAR(200);

-- Support branch-scoped board filters and room-type searches for this feature.
CREATE INDEX idx_room_branch_active_status_number ON room (branch_id, active, status, number, id);
CREATE INDEX idx_room_branch_type_number ON room (branch_id, room_type_id, number, id);
