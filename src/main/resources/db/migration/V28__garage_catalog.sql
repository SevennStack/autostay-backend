-- =====================================================================
--  Catálogo de garajes por sucursal.
--  Cada habitación sigue guardando su garage_number (las consultas existentes no cambian);
--  el catálogo permite registrar garajes antes de crear la habitación y elegirlos de una lista.
-- =====================================================================

CREATE TABLE garage (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL REFERENCES branch (id),
    code VARCHAR(10) NOT NULL CHECK (code ~ '^[A-Za-z0-9-]{1,10}$'),
    description VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (branch_id, code)
);

-- Los garajes que ya usan las habitaciones entran al catálogo
INSERT INTO garage (branch_id, code)
SELECT DISTINCT branch_id, garage_number FROM room
ON CONFLICT (branch_id, code) DO NOTHING;

-- Una habitación creada por otro camino (semillas, scripts) registra su garaje en el catálogo
CREATE FUNCTION fn_room_garage_in_catalog() RETURNS trigger AS $$
BEGIN
    INSERT INTO garage (branch_id, code) VALUES (NEW.branch_id, NEW.garage_number)
    ON CONFLICT (branch_id, code) DO NOTHING;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_room_garage_in_catalog
    AFTER INSERT OR UPDATE OF garage_number, branch_id ON room
    FOR EACH ROW EXECUTE FUNCTION fn_room_garage_in_catalog();
