package com.sevennstack.autostay.orders.domain.repository;

import com.sevennstack.autostay.orders.domain.dto.ProductCategory;
import com.sevennstack.autostay.orders.domain.dto.ProductDetails;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Defines persistence operations for the global product catalog. */
public interface ProductRepository {
    /** Returns all categories in stable name order. */
    List<ProductCategory> findCategories();

    /** Finds a category by its identifier. */
    Optional<ProductCategory> findCategoryById(int id);

    /** Checks whether the category exists. */
    boolean categoryExists(int id);

    /** Inserts a category and returns its generated identifier. */
    int createCategory(String name);

    /** Renames an existing category, returning empty when its identifier is unknown. */
    Optional<ProductCategory> renameCategory(int id, String name);

    /** Returns products, optionally limiting the result to active products. */
    List<ProductDetails> findProducts(boolean activeOnly);

    /** Finds a product, optionally hiding inactive products. */
    Optional<ProductDetails> findProductById(int id, boolean activeOnly);

    /** Inserts a product and returns its generated identifier. */
    int createProduct(int categoryId, String name, BigDecimal price, boolean requiresKitchen);

    /** Updates editable product fields, returning empty when its identifier is unknown. */
    Optional<ProductDetails> updateProduct(int id, int categoryId, String name,
            BigDecimal price, boolean requiresKitchen);

    /** Changes product availability, returning empty when its identifier is unknown. */
    Optional<ProductDetails> setProductActive(int id, boolean active);
}