-- An order item may deduct stock only once. Cancellation returns, when implemented,
-- must be separate compensating ENTRY movements, never deletion of its original exit.
CREATE UNIQUE INDEX uq_inventory_movement_order_exit ON inventory_movement (order_item_id)
    WHERE type = 'EXIT' AND order_item_id IS NOT NULL;
