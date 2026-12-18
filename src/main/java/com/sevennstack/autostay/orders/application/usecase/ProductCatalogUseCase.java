package com.sevennstack.autostay.orders.application.usecase;

import com.sevennstack.autostay.inventory.application.usecase.InventoryUseCase;
import com.sevennstack.autostay.orders.application.model.CatalogProduct;
import com.sevennstack.autostay.orders.domain.dto.ProductCategory;
import com.sevennstack.autostay.orders.domain.dto.ProductDetails;
import com.sevennstack.autostay.orders.domain.repository.ProductRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.service.AuditUserContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies authorization and business rules to product categories and products. */
@Service
@Transactional(readOnly = true)
public class ProductCatalogUseCase {
    private final ProductRepository productRepository;
    private final InventoryUseCase inventoryUseCase;
    private final AuditUserContext auditUserContext;

    /** Creates the catalog use case.
     *
     * @param productRepository catalog persistence contract
     * @param inventoryUseCase branch-scoped stock read capability
     * @param auditUserContext transaction-local audit actor context
     */
    public ProductCatalogUseCase(ProductRepository productRepository, InventoryUseCase inventoryUseCase,
            AuditUserContext auditUserContext) {
        this.productRepository = productRepository;
        this.inventoryUseCase = inventoryUseCase;
        this.auditUserContext = auditUserContext;
    }

    /** Lists categories for administrator catalog management.
     *
     * @param actor authenticated caller
     * @return all categories
     */
    public List<ProductCategory> categories(AuthenticatedUser actor) {
        requireAdministrator(actor);
        return productRepository.findCategories();
    }

    /** Finds one category for administrator catalog management.
     *
     * @param actor authenticated administrator
     * @param id category identifier
     * @return matching category
     */
    public ProductCategory administratorCategory(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        validateIdentifier(id);
        var category = productRepository.findCategoryById(id);
        if (category.isEmpty()) {
            throw new ResourceNotFoundException("product_category_not_found");
        }
        return category.get();
    }

    /** Creates a category after normalizing its name.
     *
     * @param actor authenticated administrator
     * @param name requested category name
     * @return saved category
     */
    @Transactional
    public ProductCategory createCategory(AuthenticatedUser actor, String name) {
        requireAdministrator(actor);
        String normalizedName = validateName(name, 40);
        auditUserContext.setCurrentUser(actor.userId());

        // The unique constraint remains the final guard against concurrent duplicate names.
        try {
            int id = productRepository.createCategory(normalizedName);
            var category = productRepository.findCategoryById(id);
            if (category.isEmpty()) {
                throw new IllegalStateException("Created category was not returned");
            }
            return category.get();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("product_category_name_taken");
        }
    }

    /** Renames an existing category without deleting references.
     *
     * @param actor authenticated administrator
     * @param id category identifier
     * @param name new category name
     * @return updated category
     */
    @Transactional
    public ProductCategory renameCategory(AuthenticatedUser actor, int id, String name) {
        requireAdministrator(actor);
        validateIdentifier(id);
        String normalizedName = validateName(name, 40);
        auditUserContext.setCurrentUser(actor.userId());

        // Keep category references stable while allowing their display name to change.
        try {
            var category = productRepository.renameCategory(id, normalizedName);
            if (category.isEmpty()) {
                throw new ResourceNotFoundException("product_category_not_found");
            }
            return category.get();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("product_category_name_taken");
        }
    }

    /** Lists active and inactive products for administrator management.
     *
     * @param actor authenticated administrator
     * @return all products
     */
    public List<ProductDetails> administratorProducts(AuthenticatedUser actor) {
        requireAdministrator(actor);
        return productRepository.findProducts(false);
    }

    /** Finds one product for administrator management.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @return matching product
     */
    public ProductDetails administratorProduct(AuthenticatedUser actor, int id) {
        requireAdministrator(actor);
        validateIdentifier(id);
        var product = productRepository.findProductById(id, false);
        if (product.isEmpty()) {
            throw new ResourceNotFoundException("product_not_found");
        }
        return product.get();
    }

    /** Lists active products with branch stock for reception and kitchen catalog use.
     *
     * @param actor authenticated caller
     * @return active products and available branch stock when the actor has a branch
     */
    public List<CatalogProduct> activeProducts(AuthenticatedUser actor) {
        requireCatalogReader(actor);
        List<ProductDetails> products = productRepository.findProducts(true);
        List<Integer> productIds = new ArrayList<>();
        for (ProductDetails product : products) {
            productIds.add(product.id());
        }

        Map<Integer, Integer> stockByProduct = inventoryUseCase.catalogStock(actor, productIds);
        List<CatalogProduct> catalog = new ArrayList<>();
        for (ProductDetails product : products) {
            catalog.add(new CatalogProduct(product, stockByProduct.get(product.id())));
        }
        return catalog;
    }

    /** Resolves the current active product for order pricing.
     *
     * @param actor authenticated receptionist or kitchen user
     * @param id product identifier
     * @return active product with its current price
     */
    public ProductDetails activeProductForOrder(AuthenticatedUser actor, int id) {
        requireCatalogReader(actor);
        validateIdentifier(id);
        var product = productRepository.findProductById(id, false);
        if (product.isEmpty()) {
            throw new ResourceNotFoundException("product_not_found");
        }
        if (!product.get().active()) {
            throw new ConflictException("product_inactive");
        }
        return product.get();
    }

    /** Creates a product using a valid category and positive catalog price.
     *
     * @param actor authenticated administrator
     * @param categoryId category identifier
     * @param name product name
     * @param price current catalog price
     * @param requiresKitchen whether kitchen preparation is required
     * @return saved product
     */
    @Transactional
    public ProductDetails createProduct(AuthenticatedUser actor, int categoryId, String name,
            BigDecimal price, boolean requiresKitchen) {
        requireAdministrator(actor);
        validateProduct(categoryId, name, price);
        auditUserContext.setCurrentUser(actor.userId());

        // Product names are unique in V11, so translate concurrent conflicts into a stable API error.
        try {
            int id = productRepository.createProduct(categoryId, name.strip(), price, requiresKitchen);
            var product = productRepository.findProductById(id, false);
            if (product.isEmpty()) {
                throw new IllegalStateException("Created product was not returned");
            }
            return product.get();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("product_name_taken");
        }
    }

    /** Updates editable product fields without changing its active flag.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @param categoryId category identifier
     * @param name product name
     * @param price current catalog price
     * @param requiresKitchen whether kitchen preparation is required
     * @return updated product
     */
    @Transactional
    public ProductDetails updateProduct(AuthenticatedUser actor, int id, int categoryId, String name,
            BigDecimal price, boolean requiresKitchen) {
        requireAdministrator(actor);
        validateIdentifier(id);
        validateProduct(categoryId, name, price);
        auditUserContext.setCurrentUser(actor.userId());

        // Keeping activation separate prevents a profile edit from accidentally publishing a product.
        try {
            var product = productRepository.updateProduct(id, categoryId, name.strip(), price, requiresKitchen);
            if (product.isEmpty()) {
                throw new ResourceNotFoundException("product_not_found");
            }
            return product.get();
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("product_name_taken");
        }
    }

    /** Activates or deactivates a product without deleting order history.
     *
     * @param actor authenticated administrator
     * @param id product identifier
     * @param active requested availability
     * @return updated product
     */
    @Transactional
    public ProductDetails setProductActive(AuthenticatedUser actor, int id, boolean active) {
        requireAdministrator(actor);
        validateIdentifier(id);
        auditUserContext.setCurrentUser(actor.userId());
        var product = productRepository.setProductActive(id, active);
        if (product.isEmpty()) {
            throw new ResourceNotFoundException("product_not_found");
        }
        return product.get();
    }

    /** Requires the administrator role for management operations. */
    private void requireAdministrator(AuthenticatedUser actor) {
        if (actor == null || actor.role() != Role.ADMINISTRATOR) {
            throw new ForbiddenException();
        }
    }

    /** Restricts the public catalog to roles that place or prepare orders. */
    private void requireCatalogReader(AuthenticatedUser actor) {
        if (actor == null || (actor.role() != Role.ADMINISTRATOR && actor.role() != Role.RECEPTIONIST
                && actor.role() != Role.KITCHEN)) {
            throw new ForbiddenException();
        }
    }

    /** Validates and trims a catalog name. */
    private String validateName(String name, int maximumLength) {
        if (name == null || name.isBlank()) {
            throw new InvalidRequestException();
        }
        String normalizedName = name.strip();
        if (normalizedName.isEmpty() || normalizedName.length() > maximumLength) {
            throw new InvalidRequestException();
        }
        return normalizedName;
    }

    /** Validates a product's category, name, and stored numeric precision. */
    private void validateProduct(int categoryId, String name, BigDecimal price) {
        validateIdentifier(categoryId);
        validateName(name, 80);
        if (!productRepository.categoryExists(categoryId)) {
            throw new ResourceNotFoundException("product_category_not_found");
        }
        if (price == null || price.signum() <= 0 || price.scale() > 2
                || price.precision() - price.scale() > 8) {
            throw new InvalidRequestException();
        }
    }

    /** Rejects non-positive identifiers before accessing persistence. */
    private void validateIdentifier(int id) {
        if (id <= 0) {
            throw new InvalidRequestException();
        }
    }
}