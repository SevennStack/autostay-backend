package com.sevennstack.autostay.orders.application.usecase;

import com.sevennstack.autostay.billing.application.usecase.BillingUseCase;
import com.sevennstack.autostay.inventory.application.usecase.InventoryUseCase;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.orders.application.event.OrderQueueChanged;
import com.sevennstack.autostay.orders.application.model.KitchenOrderStatusResult;
import com.sevennstack.autostay.orders.domain.dto.OrderCommand;
import com.sevennstack.autostay.orders.domain.dto.OrderDetails;
import com.sevennstack.autostay.orders.domain.dto.OrderItemCommand;
import com.sevennstack.autostay.orders.domain.dto.OrderItemDetails;
import com.sevennstack.autostay.orders.domain.dto.OrderState;
import com.sevennstack.autostay.orders.domain.dto.ProductDetails;
import com.sevennstack.autostay.orders.domain.dto.StayOrderTarget;
import com.sevennstack.autostay.orders.domain.dto.CheckoutConsumptionLine;
import com.sevennstack.autostay.orders.domain.dto.CheckoutConsumptionPreview;
import com.sevennstack.autostay.orders.domain.enums.OrderStatus;
import com.sevennstack.autostay.orders.domain.repository.OrderRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates order pricing, inventory movements, kitchen states, and checkout totals. */
@Service
@Transactional(readOnly = true)
public class OrdersUseCase {
    private static final BigDecimal MAX_STORED_AMOUNT = new BigDecimal("99999999.99");
    private static final Comparator<OrderItemDetails> STOCK_LOCK_ORDER = new Comparator<>() {
        /** Orders stock updates by product and then item identifier to reduce deadlock risk. */
        @Override
        public int compare(OrderItemDetails first, OrderItemDetails second) {
            int productComparison = Integer.compare(first.productId(), second.productId());
            if (productComparison != 0) {
                return productComparison;
            }
            return Integer.compare(first.id(), second.id());
        }
    };

    private final OrderRepository orderRepository;
    private final ProductCatalogUseCase productCatalogUseCase;
    private final InventoryUseCase inventoryUseCase;
    private final BillingUseCase billingUseCase;
    private final AuditUserContext auditUserContext;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    /** Creates the order application service.
     *
     * @param orderRepository order persistence contract
     * @param productCatalogUseCase authoritative product catalog operations
     * @param inventoryUseCase inventory stock movement operations
     * @param auditUserContext authenticated user context for audited writes
     * @param clock server clock for delivery timestamps
     * @param events publisher for the real-time kitchen channel
     */
    public OrdersUseCase(OrderRepository orderRepository, ProductCatalogUseCase productCatalogUseCase,
            InventoryUseCase inventoryUseCase, BillingUseCase billingUseCase,
            AuditUserContext auditUserContext, Clock clock, ApplicationEventPublisher events) {
        this.orderRepository = orderRepository;
        this.productCatalogUseCase = productCatalogUseCase;
        this.inventoryUseCase = inventoryUseCase;
        this.billingUseCase = billingUseCase;
        this.auditUserContext = auditUserContext;
        this.clock = clock;
        this.events = events;
    }

    /** Registers an order and deducts its stock within the same transaction.
     *
     * @param actor authenticated receptionist
     * @param command requested stay, origin, products, and quantities
     * @return saved order with the catalog prices captured on its lines
     */
    @Transactional
    public OrderDetails createOrder(AuthenticatedUser actor, OrderCommand command) {
        requireReceptionist(actor);
        validateCommand(command);

        // Lock the stay before inserting so checkout and order creation serialize on the same row.
        lockActiveStay(actor, command.stayId());
        if (billingUseCase.hasIssuedChargeForStay(actor, command.stayId())) {
            throw new ConflictException("stay_charge_already_issued");
        }
        List<ProductDetails> products = new ArrayList<>();
        BigDecimal orderTotal = BigDecimal.ZERO;
        for (OrderItemCommand item : command.items()) {
            ProductDetails product = productCatalogUseCase.activeProductForOrder(actor, item.productId());
            BigDecimal itemTotal = product.price().multiply(BigDecimal.valueOf(item.quantity()));
            orderTotal = orderTotal.add(itemTotal);
            if (itemTotal.compareTo(MAX_STORED_AMOUNT) > 0 || orderTotal.compareTo(MAX_STORED_AMOUNT) > 0) {
                throw new InvalidRequestException();
            }
            products.add(product);
        }
        BigDecimal existingConsumption = orderRepository.calculateConsumption(command.stayId());
        if (existingConsumption.add(orderTotal).compareTo(MAX_STORED_AMOUNT) > 0) {
            throw new InvalidRequestException();
        }

        auditUserContext.setCurrentUser(actor.userId());
        int orderId = orderRepository.createOrder(actor.userId(), command);
        for (int index = 0; index < command.items().size(); index++) {
            OrderItemCommand item = command.items().get(index);
            ProductDetails product = products.get(index);
            int itemId = orderRepository.createItem(orderId, product.id(), item.quantity(), product.price());

            // Inventory owns stock mutation and the compensating movement contract.
            inventoryUseCase.deductForOrder(actor, itemId);
        }
        events.publishEvent(new OrderQueueChanged(actor.branchId(), orderId, OrderStatus.PENDING.name()));
        return requireOrder(orderRepository.findOrder(orderId));
    }

    /** Lists orders associated with a stay in the caller's branch.
     *
     * @param actor authenticated receptionist
     * @param stayId stay identifier
     * @return all orders for the stay, including cancelled history
     */
    public List<OrderDetails> ordersForStay(AuthenticatedUser actor, int stayId) {
        requireReceptionist(actor);
        validateIdentifier(stayId);
        StayOrderTarget stay = requireStay(orderRepository.findStay(stayId));
        requireSameBranch(actor, stay.branchId());
        return orderRepository.findOrdersForStay(stayId);
    }

    /** Lists orders in the authenticated receptionist's branch.
     *
     * @param actor authenticated receptionist
     * @param status optional order status
     * @return matching orders in chronological order
     */
    public List<OrderDetails> ordersForBranch(AuthenticatedUser actor, OrderStatus status) {
        // Kitchen may review what it already delivered in its branch; everything else stays with reception.
        if (actor != null && actor.role() == Role.KITCHEN && status == OrderStatus.DELIVERED) {
            requireKitchen(actor);
        } else {
            requireReceptionist(actor);
        }
        return orderRepository.findOrdersByBranch(actor.branchId(), status);
    }

    /** Finds one order in the caller's branch.
     *
     * @param actor authenticated receptionist
     * @param orderId order identifier
     * @return requested order
     */
    public OrderDetails order(AuthenticatedUser actor, int orderId) {
        requireReceptionist(actor);
        validateIdentifier(orderId);
        OrderDetails order = requireOrder(orderRepository.findOrder(orderId));
        StayOrderTarget stay = requireStay(orderRepository.findStay(order.stayId()));
        requireSameBranch(actor, stay.branchId());
        return order;
    }

    /** Lists pending and preparing orders for the authenticated kitchen branch.
     *
     * @param actor authenticated kitchen user
     * @return open orders in chronological order
     */
    public List<OrderDetails> kitchenOrders(AuthenticatedUser actor) {
        requireKitchen(actor);
        return orderRepository.findOpenOrders(actor.branchId());
    }

    /** Advances an order through the valid kitchen lifecycle.
     *
     * @param actor authenticated kitchen user
     * @param orderId order identifier
     * @param requestedStatus requested next status
     * @return updated order and delivery-time stock alerts
     */
    @Transactional
    public KitchenOrderStatusResult updateKitchenStatus(AuthenticatedUser actor, int orderId,
            OrderStatus requestedStatus) {
        requireKitchen(actor);
        validateIdentifier(orderId);
        if (requestedStatus == null) {
            throw new InvalidRequestException();
        }
        OrderState order = requireOrderState(orderRepository.lockOrder(orderId));
        requireSameBranch(actor, order.branchId());

        // Only kitchen can advance each order one state at a time; delivery identity is server supplied.
        boolean preparing = order.status() == OrderStatus.PENDING && requestedStatus == OrderStatus.PREPARING;
        boolean delivering = order.status() == OrderStatus.PREPARING && requestedStatus == OrderStatus.DELIVERED;
        if (!preparing && !delivering) {
            throw new ConflictException("invalid_order_transition");
        }
        Integer deliveredBy = null;
        Instant deliveredAt = null;
        if (delivering) {
            deliveredBy = actor.userId();
            deliveredAt = clock.instant();
        }
        auditUserContext.setCurrentUser(actor.userId());
        if (!orderRepository.updateStatus(orderId, requestedStatus, deliveredBy, deliveredAt)) {
            throw new ConflictException("order_state_changed");
        }
        OrderDetails updatedOrder = requireOrder(orderRepository.findOrder(orderId));
        List<StockAlert> lowStockAlerts = List.of();
        if (delivering) {
            List<Integer> productIds = new ArrayList<>();
            for (OrderItemDetails item : updatedOrder.items()) {
                productIds.add(item.productId());
            }
            lowStockAlerts = inventoryUseCase.currentLowStockAlertsForKitchen(actor, productIds);
        }
        events.publishEvent(new OrderQueueChanged(order.branchId(), orderId, requestedStatus.name()));
        return new KitchenOrderStatusResult(updatedOrder, lowStockAlerts);
    }

    /** Cancels an undelivered order and requests a compensating stock entry for every item.
     *
     * @param actor authenticated receptionist
     * @param orderId order identifier
     * @return cancelled order, or the existing cancellation on a retry
     */
    @Transactional
    public OrderDetails cancelOrder(AuthenticatedUser actor, int orderId) {
        requireReceptionist(actor);
        validateIdentifier(orderId);
        OrderState state = requireOrderState(orderRepository.lockOrder(orderId));
        requireSameBranch(actor, state.branchId());
        if (state.status() == OrderStatus.CANCELLED) {
            return requireOrder(orderRepository.findOrder(orderId));
        }
        if (state.status() == OrderStatus.DELIVERED || state.chargeId() != null) {
            throw new ConflictException("delivered_order_cannot_be_cancelled");
        }
        if (state.status() != OrderStatus.PENDING && state.status() != OrderStatus.PREPARING) {
            throw new ConflictException("invalid_order_transition");
        }

        OrderDetails order = requireOrder(orderRepository.findOrder(orderId));
        auditUserContext.setCurrentUser(actor.userId());
        List<OrderItemDetails> stockItems = new ArrayList<>(order.items());
        stockItems.sort(STOCK_LOCK_ORDER);
        for (OrderItemDetails item : stockItems) {
            inventoryUseCase.returnForCancelledOrder(actor, item.id());
        }
        if (!orderRepository.updateStatus(orderId, OrderStatus.CANCELLED, null, null)) {
            throw new ConflictException("order_state_changed");
        }
        events.publishEvent(new OrderQueueChanged(state.branchId(), orderId, OrderStatus.CANCELLED.name()));
        return requireOrder(orderRepository.findOrder(orderId));
    }

    /** Returns the consumption total after verifying every active order is ready for checkout.
     *
     * @param actor authenticated receptionist coordinating checkout
     * @param stayId active stay identifier
     * @return total of all non-cancelled order line snapshots
     */
    @Transactional
    public BigDecimal consumptionForCheckout(AuthenticatedUser actor, int stayId) {
        requireCheckoutOrders(actor, stayId);
        return orderRepository.calculateConsumption(stayId);
    }

    /** Previews uncharged delivered-order lines and counts kitchen orders without locking or writing.
     *
     * @param actor authenticated receptionist coordinating checkout
     * @param stayId active stay identifier
     * @return delivered consumption and pending-order count
     */
    public CheckoutConsumptionPreview checkoutPreview(AuthenticatedUser actor, int stayId) {
        List<OrderDetails> orders = ordersForStay(actor, stayId);
        List<CheckoutConsumptionLine> lines = new ArrayList<>();
        BigDecimal consumptionAmount = BigDecimal.ZERO;
        int pendingOrders = 0;

        for (OrderDetails order : orders) {
            if (order.status() == OrderStatus.CANCELLED || order.chargeId() != null) {
                continue;
            }
            if (order.status() == OrderStatus.PENDING || order.status() == OrderStatus.PREPARING) {
                pendingOrders++;
                continue;
            }
            if (order.status() != OrderStatus.DELIVERED) {
                continue;
            }

            consumptionAmount = consumptionAmount.add(order.total());
            for (OrderItemDetails item : order.items()) {
                lines.add(new CheckoutConsumptionLine(order.id(), item.productName(),
                        item.quantity(), item.subtotal()));
            }
        }
        return new CheckoutConsumptionPreview(consumptionAmount, lines, pendingOrders);
    }

    /** Associates all non-cancelled orders with the charge created for checkout.
     *
     * @param actor authenticated receptionist coordinating checkout
     * @param stayId active stay identifier
     * @param chargeId charge identifier created by Billing
     */
    @Transactional
    public void associateOrdersWithCharge(AuthenticatedUser actor, int stayId, int chargeId) {
        if (chargeId <= 0) {
            throw new InvalidRequestException();
        }
        List<OrderState> orders = requireCheckoutOrders(actor, stayId);
        int expectedCount = 0;
        for (OrderState order : orders) {
            if (order.status() != OrderStatus.CANCELLED) {
                expectedCount++;
            }
        }

        auditUserContext.setCurrentUser(actor.userId());
        int updatedCount = orderRepository.attachToCharge(stayId, chargeId);
        if (updatedCount != expectedCount) {
            throw new ConflictException("order_already_charged");
        }
    }

    /** Ensures retries of a partially paid checkout use only orders already linked to its charge.
     *
     * @param actor authenticated receptionist coordinating checkout
     * @param stayId active stay identifier
     * @param chargeId previously issued charge identifier
     */
    @Transactional
    public void validateExistingChargeOrders(AuthenticatedUser actor, int stayId, int chargeId) {
        if (chargeId < 1) {
            throw new InvalidRequestException();
        }
        requireReceptionist(actor);
        validateIdentifier(stayId);
        StayOrderTarget stay = lockActiveStay(actor, stayId);
        List<OrderState> orders = orderRepository.lockOrdersForStay(stay.id());
        for (OrderState order : orders) {
            if (order.status() == OrderStatus.CANCELLED) {
                continue;
            }
            if (order.status() != OrderStatus.DELIVERED) {
                throw new ConflictException("orders_not_ready_for_checkout");
            }
            if (!Integer.valueOf(chargeId).equals(order.chargeId())) {
                throw new ConflictException("orders_changed_after_charge");
            }
        }
    }

    /** Locks the stay and its orders, then rejects pending, charged, or out-of-branch data. */
    private List<OrderState> requireCheckoutOrders(AuthenticatedUser actor, int stayId) {
        requireReceptionist(actor);
        validateIdentifier(stayId);
        StayOrderTarget stay = lockActiveStay(actor, stayId);
        List<OrderState> orders = orderRepository.lockOrdersForStay(stay.id());
        for (OrderState order : orders) {
            if (order.status() == OrderStatus.CANCELLED) {
                continue;
            }
            if (order.chargeId() != null) {
                throw new ConflictException("order_already_charged");
            }
            if (order.status() != OrderStatus.DELIVERED) {
                throw new ConflictException("orders_not_ready_for_checkout");
            }
        }
        return orders;
    }

    /** Locks and validates that a stay is active and belongs to the caller's branch. */
    private StayOrderTarget lockActiveStay(AuthenticatedUser actor, int stayId) {
        StayOrderTarget stay = requireStay(orderRepository.lockStay(stayId));
        requireSameBranch(actor, stay.branchId());
        if (!"ACTIVE".equals(stay.status())) {
            throw new ConflictException("stay_not_active");
        }
        return stay;
    }

    /** Validates an order command before the stay lock or any write. */
    private void validateCommand(OrderCommand command) {
        if (command == null || command.origin() == null || command.items() == null || command.items().isEmpty()) {
            throw new InvalidRequestException();
        }
        validateIdentifier(command.stayId());
        Set<Integer> productIds = new HashSet<>();
        for (OrderItemCommand item : command.items()) {
            if (item == null || item.productId() <= 0 || item.quantity() <= 0) {
                throw new InvalidRequestException();
            }
            if (!productIds.add(item.productId())) {
                throw new ConflictException("duplicate_order_product");
            }
        }
    }

    /** Requires a receptionist with a branch identity. */
    private void requireReceptionist(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.RECEPTIONIST || actor.branchId() == null) {
            throw new ForbiddenException();
        }
    }

    /** Requires a kitchen user with a branch identity. */
    private void requireKitchen(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.KITCHEN || actor.branchId() == null) {
            throw new ForbiddenException();
        }
    }

    /** Rejects a stay or order from a different branch. */
    private void requireSameBranch(AuthenticatedUser actor, int branchId) {
        if (!Integer.valueOf(branchId).equals(actor.branchId())) {
            throw new ForbiddenException();
        }
    }

    /** Resolves a stay or raises the standard not-found response. */
    private StayOrderTarget requireStay(java.util.Optional<StayOrderTarget> result) {
        if (result.isEmpty()) {
            throw new ResourceNotFoundException("stay_not_found");
        }
        return result.get();
    }

    /** Resolves a locked order state or raises the standard not-found response. */
    private OrderState requireOrderState(java.util.Optional<OrderState> result) {
        if (result.isEmpty()) {
            throw new ResourceNotFoundException("order_not_found");
        }
        return result.get();
    }

    /** Resolves an order projection or raises the standard not-found response. */
    private OrderDetails requireOrder(java.util.Optional<OrderDetails> result) {
        if (result.isEmpty()) {
            throw new ResourceNotFoundException("order_not_found");
        }
        return result.get();
    }

    /** Rejects non-positive identifiers before accessing persistence. */
    private void validateIdentifier(int id) {
        if (id <= 0) {
            throw new InvalidRequestException();
        }
    }
}