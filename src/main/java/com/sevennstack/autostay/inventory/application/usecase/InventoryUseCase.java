package com.sevennstack.autostay.inventory.application.usecase;

import com.sevennstack.autostay.inventory.domain.dto.InventoryMovement;
import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.inventory.domain.dto.StockItem;
import com.sevennstack.autostay.inventory.domain.enums.InventoryView;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import com.sevennstack.autostay.inventory.domain.repository.InventoryMovementRepository;
import com.sevennstack.autostay.inventory.domain.repository.InventoryRepository;
import com.sevennstack.autostay.inventory.domain.repository.StockAlertRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class InventoryUseCase {
    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final StockAlertRepository stockAlertRepository;
    private final Clock clock;

    public InventoryUseCase(InventoryRepository inventoryRepository,
            InventoryMovementRepository inventoryMovementRepository, StockAlertRepository stockAlertRepository, Clock clock) {
        this.inventoryRepository = inventoryRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.stockAlertRepository = stockAlertRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<StockItem> list(AuthenticatedUser actor, InventoryQuery query) {
        return inventoryRepository.search(scope(actor, query, InventoryView.STOCK));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<InventoryMovement> movements(AuthenticatedUser actor, InventoryQuery query) {
        return inventoryMovementRepository.search(scope(actor, query, InventoryView.MOVEMENTS));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<StockAlert> alerts(AuthenticatedUser actor, InventoryQuery query) {
        return stockAlertRepository.search(scope(actor, query, InventoryView.ALERTS));
    }

    /** Reads catalog stock for the caller's branch without exposing inventory administration operations.
     *
     * @param actor authenticated catalog reader
     * @param productIds products in the active catalog
     * @return stock by product, or an empty map for a global administrator without a branch
     */
    @Transactional(readOnly = true)
    public Map<Integer, Integer> catalogStock(AuthenticatedUser actor, List<Integer> productIds) {
        requireCatalogStockReader(actor);
        if (productIds == null) {
            throw new InvalidRequestException();
        }
        Map<Integer, Integer> stockByProduct = new HashMap<>();
        for (Integer productId : productIds) {
            if (productId == null || productId <= 0) {
                throw new InvalidRequestException();
            }
            stockByProduct.put(productId, 0);
        }
        if (actor.branchId() == null) {
            return Map.of();
        }
        if (productIds.isEmpty()) {
            return Map.of();
        }

        // Products without an inventory row have no available units in this branch.
        for (StockItem item : inventoryRepository.findByBranchAndProducts(actor.branchId(), productIds)) {
            stockByProduct.put(item.productId(), item.stock());
        }
        return Map.copyOf(stockByProduct);
    }

    /** Reads current low-stock alerts for a delivered order in the kitchen user's branch.
     *
     * @param actor authenticated kitchen user
     * @param productIds products included in the delivered order
     * @return unresolved alerts for those products
     */
    @Transactional(readOnly = true)
    public List<StockAlert> currentLowStockAlertsForKitchen(AuthenticatedUser actor, List<Integer> productIds) {
        if (actor == null || actor.role() != Role.KITCHEN || actor.branchId() == null || actor.branchId() < 1) {
            throw new ForbiddenException();
        }
        if (productIds == null) {
            throw new InvalidRequestException();
        }
        for (Integer productId : productIds) {
            if (productId == null || productId <= 0) {
                throw new InvalidRequestException();
            }
        }
        if (productIds.isEmpty()) {
            return List.of();
        }
        return stockAlertRepository.findUnresolvedByBranchAndProducts(actor.branchId(), productIds);
    }

    public StockItem get(AuthenticatedUser actor, int branchId, int productId) {
        requireAdministrator(actor);
        requireIds(branchId, productId);
        return find(branchId, productId, false);
    }

    @Transactional
    public StockItem create(AuthenticatedUser actor, int branchId, int productId, int minimumStock) {
        requireAdministrator(actor);
        requireIds(branchId, productId);
        requireMinimum(minimumStock);
        requireBranch(branchId);
        if (!inventoryRepository.activeProductExists(productId)) {
            throw new ResourceNotFoundException("active_product_not_found");
        }
        // ON CONFLICT handles concurrent initialization without losing an existing stock balance.
        if (!inventoryRepository.create(branchId, productId, minimumStock)) {
            throw new ConflictException("inventory_already_exists");
        }
        return find(branchId, productId, false);
    }

    @Transactional
    public StockItem setMinimum(AuthenticatedUser actor, int branchId, int productId, int minimumStock) {
        requireAdministrator(actor);
        requireIds(branchId, productId);
        requireMinimum(minimumStock);
        find(branchId, productId, true);
        inventoryRepository.setMinimumStock(branchId, productId, minimumStock);
        inventoryRepository.reconcileAlerts(branchId, productId, clock.instant());
        return find(branchId, productId, false);
    }

    @Transactional
    public InventoryMovement enter(AuthenticatedUser actor, int branchId, int productId, int quantity, String note) {
        requireAdministrator(actor);
        requireIds(branchId, productId);
        if (quantity <= 0) throw new InvalidRequestException();
        note = normalizeNote(note);
        StockItem item = find(branchId, productId, true);
        if (!item.productActive()) throw new ConflictException("product_inactive");
        if ((long) item.stock() + quantity > Integer.MAX_VALUE) throw new ConflictException("stock_limit_exceeded");
        var now = clock.instant();
        inventoryRepository.setStock(branchId, productId, item.stock() + quantity);
        var movement = inventoryMovementRepository.create(branchId, productId, MovementType.ENTRY,
                quantity, null, actor.userId(), now, note);
        inventoryRepository.reconcileAlerts(branchId, productId, now);
        return movement;
    }

    /** Applies a signed physical-count difference without replacing or deleting movement history. */
    @Transactional
    public InventoryMovement adjust(AuthenticatedUser actor, int branchId, int productId, int quantity, String note) {
        requireAdministrator(actor);
        requireIds(branchId, productId);
        if (quantity == 0) throw new InvalidRequestException();
        note = normalizeNote(note);
        if (note == null) throw new InvalidRequestException();
        StockItem stock = find(branchId, productId, true);
        long adjusted = (long) stock.stock() + quantity;
        if (adjusted < 0) throw new InvalidRequestException("negative_stock");
        if (adjusted > Integer.MAX_VALUE) throw new ConflictException("stock_limit_exceeded");
        var now = clock.instant();
        // Physical corrections also apply to inactive products whose units still exist in a branch.
        inventoryRepository.setStock(branchId, productId, (int) adjusted);
        var movement = inventoryMovementRepository.create(branchId, productId, MovementType.ADJUSTMENT,
                quantity, null, actor.userId(), now, note);
        inventoryRepository.reconcileAlerts(branchId, productId, now);
        return movement;
    }

    /** Called by orders after saving its item, inside the same transaction. No HTTP exit endpoint. */
    @Transactional(propagation = Propagation.MANDATORY)
    public InventoryMovement deductForOrder(AuthenticatedUser actor, int orderItemId) {
        if (actor == null || actor.role() != Role.RECEPTIONIST || actor.branchId() == null) {
            throw new ForbiddenException();
        }
        if (orderItemId <= 0) throw new InvalidRequestException();
        var orderItem = inventoryMovementRepository.lockOrderItem(orderItemId)
                .orElseThrow(() -> new ResourceNotFoundException("order_item_not_found"));
        if (!Integer.valueOf(orderItem.branchId()).equals(actor.branchId())) throw new ForbiddenException();
        if (!orderItem.consumable()) throw new ConflictException("order_not_active");
        var existing = inventoryMovementRepository.findExitByOrderItem(orderItemId);
        if (existing.isPresent()) {
            var movement = existing.get();
            if (movement.productId() != orderItem.productId() || movement.branchId() != orderItem.branchId()
                    || movement.quantity() != -orderItem.quantity()) {
                throw new ConflictException("order_item_changed");
            }
            return movement;
        }
        StockItem stock = find(orderItem.branchId(), orderItem.productId(), true);
        if (!stock.productActive()) throw new ConflictException("product_inactive");
        if (stock.stock() < orderItem.quantity()) throw new ConflictException("insufficient_stock");
        var now = clock.instant();
        inventoryRepository.setStock(stock.branchId(), stock.productId(), stock.stock() - orderItem.quantity());
        return inventoryMovementRepository.create(stock.branchId(), stock.productId(), MovementType.EXIT,
                -orderItem.quantity(), orderItemId, actor.userId(), now, null);
    }

    /** Restores stock for a cancelled order item with an idempotent compensating ENTRY movement.
     *
     * @param actor authenticated receptionist who cancels the order
     * @param orderItemId item whose original EXIT must be compensated
     * @return existing or newly created compensating movement
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public InventoryMovement returnForCancelledOrder(AuthenticatedUser actor, int orderItemId) {
        if (actor == null || actor.role() != Role.RECEPTIONIST || actor.branchId() == null) {
            throw new ForbiddenException();
        }
        if (orderItemId <= 0) {
            throw new InvalidRequestException();
        }

        // Lock the order item so retries cannot create multiple stock returns for the same item.
        var itemResult = inventoryMovementRepository.lockOrderItem(orderItemId);
        if (itemResult.isEmpty()) {
            throw new ResourceNotFoundException("order_item_not_found");
        }
        var orderItem = itemResult.get();
        if (!Integer.valueOf(orderItem.branchId()).equals(actor.branchId())) {
            throw new ForbiddenException();
        }

        var existingEntry = inventoryMovementRepository.findEntryByOrderItem(orderItemId);
        if (existingEntry.isPresent()) {
            var movement = existingEntry.get();
            if (movement.productId() != orderItem.productId() || movement.branchId() != orderItem.branchId()
                    || movement.quantity() != orderItem.quantity()) {
                throw new ConflictException("order_item_changed");
            }
            return movement;
        }
        if (!orderItem.cancelable()) {
            throw new ConflictException("order_not_active");
        }

        // Return only a quantity previously deducted for this exact order item.
        var originalExit = inventoryMovementRepository.findExitByOrderItem(orderItemId);
        if (originalExit.isEmpty()) {
            throw new ConflictException("order_item_exit_not_found");
        }
        var exit = originalExit.get();
        if (exit.productId() != orderItem.productId() || exit.branchId() != orderItem.branchId()
                || exit.quantity() != -orderItem.quantity()) {
            throw new ConflictException("order_item_changed");
        }

        StockItem stock = find(orderItem.branchId(), orderItem.productId(), true);
        if ((long) stock.stock() + orderItem.quantity() > Integer.MAX_VALUE) {
            throw new ConflictException("stock_limit_exceeded");
        }
        var now = clock.instant();
        inventoryRepository.setStock(stock.branchId(), stock.productId(), stock.stock() + orderItem.quantity());
        var movement = inventoryMovementRepository.create(stock.branchId(), stock.productId(), MovementType.ENTRY,
                orderItem.quantity(), orderItemId, actor.userId(), now, "Cancelled order return");
        inventoryRepository.reconcileAlerts(stock.branchId(), stock.productId(), now);
        return movement;
    }

    private InventoryQuery scope(AuthenticatedUser actor, InventoryQuery query, InventoryView view) {
        requireAdministrator(actor);
        if (query == null || query.view() != view) throw new InvalidRequestException();
        Integer branchId = query.branchId() == null ? actor.branchId() : query.branchId();
        if (branchId == null || branchId <= 0) throw new InvalidRequestException("branch_required");
        requireBranch(branchId);
        return query.scopedTo(branchId);
    }

    private StockItem find(int branchId, int productId, boolean lock) {
        return inventoryRepository.find(branchId, productId, lock)
                .orElseThrow(() -> new ResourceNotFoundException("inventory_not_found"));
    }

    private void requireBranch(int branchId) {
        if (!inventoryRepository.branchExists(branchId)) throw new ResourceNotFoundException("branch_not_found");
    }

    private void requireIds(int branchId, int productId) {
        if (branchId <= 0 || productId <= 0) throw new InvalidRequestException();
    }

    private void requireMinimum(int minimumStock) {
        if (minimumStock < 0) throw new InvalidRequestException();
    }

    private String normalizeNote(String note) {
        if (note == null || note.isBlank()) return null;
        if (note.strip().length() > 200) throw new InvalidRequestException();
        return note.strip();
    }

    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) throw new ForbiddenException();
    }

    /** Restricts operational stock reads to catalog roles and their assigned branch. */
    private void requireCatalogStockReader(AuthenticatedUser actor) {
        if (actor == null || actor.userId() < 1
                || (actor.role() != Role.ADMINISTRATOR && actor.role() != Role.RECEPTIONIST
                        && actor.role() != Role.KITCHEN)) {
            throw new ForbiddenException();
        }
        if (actor.branchId() != null && actor.branchId() < 1) {
            throw new ForbiddenException();
        }
        if (actor.role() != Role.ADMINISTRATOR && actor.branchId() == null) {
            throw new ForbiddenException();
        }
    }
}
