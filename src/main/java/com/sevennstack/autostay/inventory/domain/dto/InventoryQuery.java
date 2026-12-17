package com.sevennstack.autostay.inventory.domain.dto;

import com.sevennstack.autostay.inventory.domain.enums.InventoryDirection;
import com.sevennstack.autostay.inventory.domain.enums.InventoryView;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import java.time.Instant;

public record InventoryQuery(InventoryView view, Integer branchId, Integer productId, String q,
        Boolean lowStock, Boolean resolved, MovementType type, Instant from, Instant until,
        int page, int size, String sort, InventoryDirection direction) {
    public InventoryQuery {
        q = q == null || q.isBlank() ? null : q.strip();
        if (view == null || direction == null || (branchId != null && branchId <= 0)
                || (productId != null && productId <= 0) || (q != null && q.length() > 100)
                || page < 0 || size < 1 || size > 100 || sort == null || !view.supportsSort(sort)
                || (from != null && until != null && !from.isBefore(until))
                || (view != InventoryView.STOCK && lowStock != null)
                || (view != InventoryView.ALERTS && resolved != null)
                || (view != InventoryView.MOVEMENTS && type != null)
                || (view == InventoryView.STOCK && (from != null || until != null))) {
            throw new InvalidRequestException();
        }
    }

    public InventoryQuery scopedTo(int branchId) {
        return new InventoryQuery(view, branchId, productId, q, lowStock, resolved, type,
                from, until, page, size, sort, direction);
    }

    public long offset() { return (long) page * size; }
}
