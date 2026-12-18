package com.sevennstack.autostay.orders.domain.dto;

import com.sevennstack.autostay.orders.domain.enums.OrderOrigin;
import java.util.List;

/** Contains the stay, origin, and requested items for an order. */
public record OrderCommand(int stayId, OrderOrigin origin, List<OrderItemCommand> items) {
}