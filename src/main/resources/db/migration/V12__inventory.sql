-- Current stock of each product per branch.
CREATE TABLE inventory (
    branch_id INT NOT NULL REFERENCES branch (id),
    product_id INT NOT NULL REFERENCES product (id),
    stock INT NOT NULL DEFAULT 0 CHECK (stock >= 0),
    minimum_stock INT NOT NULL DEFAULT 0 CHECK (minimum_stock >= 0),
    PRIMARY KEY (branch_id, product_id)
);

CREATE INDEX idx_inventory_product ON inventory (product_id);

-- History of stock changes. The backend must also update inventory.stock
-- in the same transaction: saving a movement does not change the stock.
CREATE TABLE inventory_movement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL,
    product_id INT NOT NULL,
    type VARCHAR(10) NOT NULL CHECK (type IN ('ENTRY', 'EXIT', 'ADJUSTMENT')),
    quantity INT NOT NULL CHECK (quantity <> 0), -- positive for ENTRY, negative for EXIT
    order_item_id INT REFERENCES customer_order_item (id),
    user_id INT NOT NULL REFERENCES user_account (id),
    moved_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    note VARCHAR(200),
    FOREIGN KEY (branch_id, product_id) REFERENCES inventory (branch_id, product_id),
    CHECK ((type = 'ENTRY' AND quantity > 0) OR (type = 'EXIT' AND quantity < 0) OR type = 'ADJUSTMENT')
);

CREATE INDEX idx_inventory_movement_product_date ON inventory_movement (branch_id, product_id, moved_at);
CREATE INDEX idx_inventory_movement_order_item ON inventory_movement (order_item_id);
CREATE INDEX idx_inventory_movement_user ON inventory_movement (user_id);

-- Low-stock alerts. Stock values are a snapshot of the moment the alert was raised.
CREATE TABLE stock_alert (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    branch_id INT NOT NULL,
    product_id INT NOT NULL,
    stock INT NOT NULL,
    minimum_stock INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved BOOLEAN NOT NULL DEFAULT FALSE,
    resolved_at TIMESTAMPTZ,
    FOREIGN KEY (branch_id, product_id) REFERENCES inventory (branch_id, product_id)
);

CREATE INDEX idx_stock_alert_product ON stock_alert (branch_id, product_id);
CREATE INDEX idx_stock_alert_unresolved ON stock_alert (branch_id) WHERE NOT resolved;

-- Raise an alert when stock drops below the minimum, but do not repeat it
-- on every sale while the product is still below that same minimum.
CREATE FUNCTION fn_create_stock_alert() RETURNS trigger AS $$
BEGIN
    IF NEW.stock < NEW.minimum_stock
       AND (TG_OP = 'INSERT' OR OLD.stock >= OLD.minimum_stock OR NEW.minimum_stock <> OLD.minimum_stock) THEN
        INSERT INTO stock_alert (branch_id, product_id, stock, minimum_stock)
        VALUES (NEW.branch_id, NEW.product_id, NEW.stock, NEW.minimum_stock);
    END IF;
    RETURN NEW;
END $$ LANGUAGE plpgsql;

CREATE TRIGGER trg_inventory_stock_alert AFTER INSERT OR UPDATE OF stock, minimum_stock ON inventory
    FOR EACH ROW EXECUTE FUNCTION fn_create_stock_alert();
