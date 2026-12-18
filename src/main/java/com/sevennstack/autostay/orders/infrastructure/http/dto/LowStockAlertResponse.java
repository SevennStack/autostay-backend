package com.sevennstack.autostay.orders.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import java.time.Instant;

/** Exposes an unresolved inventory alert in an order response.
 *
 * @param productId product currently below its configured stock minimum
 * @param stock stock snapshot when the alert was raised
 * @param minimumStock configured minimum at that time
 */
public record LowStockAlertResponse(int id, int branchId, int productId, String productName,
        int stock, int minimumStock, Instant createdAt, boolean resolved, Instant resolvedAt) {
    /** Converts the inventory alert into an order API response value.
     *
     * @param alert current inventory alert
     * @return HTTP representation
     */
    public static LowStockAlertResponse from(StockAlert alert) {
        return new LowStockAlertResponse(alert.id(), alert.branchId(), alert.productId(), alert.productName(),
                alert.stock(), alert.minimumStock(), alert.createdAt(), alert.resolved(), alert.resolvedAt());
    }
}