-- Product catalog and room orders.
CREATE TABLE product_category (
    id SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE product (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category_id SMALLINT NOT NULL REFERENCES product_category (id),
    name VARCHAR(80) NOT NULL UNIQUE,
    price NUMERIC(10, 2) NOT NULL CHECK (price > 0),
    requires_kitchen BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_product_category ON product (category_id);

-- Named customer_order because ORDER is a reserved SQL word.
CREATE TABLE customer_order (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stay_id INT NOT NULL REFERENCES stay (id),
    registered_by INT NOT NULL REFERENCES user_account (id),
    origin VARCHAR(12) NOT NULL CHECK (origin IN ('RECEPTION', 'ROOM')),
    status VARCHAR(15) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PREPARING', 'DELIVERED', 'CANCELLED')),
    ordered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivered_by INT REFERENCES user_account (id), -- kitchen user
    delivered_at TIMESTAMPTZ,
    charge_id INT REFERENCES charge (id), -- NULL = not charged yet (RN-05)
    CHECK (status <> 'DELIVERED' OR delivered_at IS NOT NULL)
);

CREATE INDEX idx_customer_order_stay ON customer_order (stay_id);
CREATE INDEX idx_customer_order_registered_by ON customer_order (registered_by);
CREATE INDEX idx_customer_order_delivered_by ON customer_order (delivered_by);
CREATE INDEX idx_customer_order_charge ON customer_order (charge_id);
-- Kitchen screen: orders still waiting, oldest first.
CREATE INDEX idx_customer_order_open ON customer_order (ordered_at) WHERE status IN ('PENDING', 'PREPARING');

CREATE TABLE customer_order_item (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id INT NOT NULL REFERENCES customer_order (id),
    product_id INT NOT NULL REFERENCES product (id),
    quantity INT NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(10, 2) NOT NULL CHECK (unit_price >= 0), -- price when the order was placed
    subtotal NUMERIC(10, 2) GENERATED ALWAYS AS (quantity * unit_price) STORED,
    UNIQUE (order_id, product_id) -- also serves searches by order
);

-- Best-selling products report.
CREATE INDEX idx_customer_order_item_product ON customer_order_item (product_id);

-- RN-05: orders can only be added to an active stay.
CREATE FUNCTION fn_require_active_stay_for_order() RETURNS trigger AS $$
BEGIN
    -- Lock the stay so it cannot be checked out while the order is being saved.
    PERFORM 1 FROM stay WHERE id = NEW.stay_id AND status = 'ACTIVE' FOR SHARE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Solo se pueden cargar pedidos a una estancia activa' USING ERRCODE = 'RN051';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_customer_order_active_stay BEFORE INSERT ON customer_order
    FOR EACH ROW EXECUTE FUNCTION fn_require_active_stay_for_order();

-- RN-05: a stay cannot be completed while it has uncharged orders.
CREATE FUNCTION fn_prevent_checkout_with_uncharged_orders() RETURNS trigger AS $$
BEGIN
    IF NEW.status = 'COMPLETED' AND OLD.status = 'ACTIVE' AND EXISTS (
        SELECT 1 FROM customer_order
        WHERE stay_id = NEW.id AND status <> 'CANCELLED' AND charge_id IS NULL
    ) THEN
        RAISE EXCEPTION 'La estancia % tiene consumos sin cobrar', NEW.id USING ERRCODE = 'RN052';
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_stay_uncharged_orders BEFORE UPDATE OF status ON stay
    FOR EACH ROW EXECUTE FUNCTION fn_prevent_checkout_with_uncharged_orders();
