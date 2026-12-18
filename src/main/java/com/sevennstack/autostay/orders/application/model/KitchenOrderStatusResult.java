package com.sevennstack.autostay.orders.application.model;

import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import java.util.List;

/** Combines a kitchen order transition with current inventory alerts.
 *
 * @param order updated order details
 * @param lowStockAlerts unresolved stock alerts for products in the order
 */
public record KitchenOrderStatusResult(OrderDetails order, List<StockAlert> lowStockAlerts) {
}