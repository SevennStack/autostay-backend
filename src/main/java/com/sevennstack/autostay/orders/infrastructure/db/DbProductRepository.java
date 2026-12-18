package com.sevennstack.autostay.orders.infrastructure.db;

import com.sevennstack.autostay.orders.domain.dto.ProductCategory;
import com.sevennstack.autostay.orders.domain.dto.ProductDetails;
import com.sevennstack.autostay.orders.domain.repository.ProductRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Persists product catalog records using the existing V11 schema. */
@Repository
public class DbProductRepository implements ProductRepository {
    private static final String PRODUCT_COLUMNS = "SELECT p.id, p.category_id, c.name AS category_name, "
            + "p.name, p.price, p.requires_kitchen, p.active FROM product p "
            + "JOIN product_category c ON c.id = p.category_id";
    private static final RowMapper<ProductCategory> CATEGORY_MAPPER = new RowMapper<>() {
        /** Maps a category row to the domain catalog representation. */
        @Override
        public ProductCategory mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ProductCategory(row.getInt("id"), row.getString("name"));
        }
    };
    private static final RowMapper<ProductDetails> PRODUCT_MAPPER = new RowMapper<>() {
        /** Maps a product row including its category display name. */
        @Override
        public ProductDetails mapRow(ResultSet row, int rowNumber) throws SQLException {
            return new ProductDetails(row.getInt("id"), row.getInt("category_id"),
                    row.getString("category_name"), row.getString("name"), row.getBigDecimal("price"),
                    row.getBoolean("requires_kitchen"), row.getBoolean("active"));
        }
    };
    private static final RowMapper<Integer> ID_MAPPER = new RowMapper<>() {
        /** Reads the generated identifier returned by a write statement. */
        @Override
        public Integer mapRow(ResultSet row, int rowNumber) throws SQLException {
            return row.getInt(1);
        }
    };

    private final JdbcTemplate jdbcTemplate;

    /** Creates the JDBC product repository.
     *
     * @param jdbcTemplate JDBC query and update helper
     */
    public DbProductRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** {@inheritDoc} */
    @Override
    public List<ProductCategory> findCategories() {
        return jdbcTemplate.query("SELECT id, name FROM product_category ORDER BY name, id", CATEGORY_MAPPER);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ProductCategory> findCategoryById(int id) {
        List<ProductCategory> categories = jdbcTemplate.query(
                "SELECT id, name FROM product_category WHERE id = ?", CATEGORY_MAPPER, id);
        if (categories.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(categories.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public boolean categoryExists(int id) {
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM product_category WHERE id = ?)", Boolean.class, id);
        return Boolean.TRUE.equals(exists);
    }

    /** {@inheritDoc} */
    @Override
    public int createCategory(String name) {
        Integer id = jdbcTemplate.queryForObject(
                "INSERT INTO product_category (name) VALUES (?) RETURNING id", Integer.class, name);
        return id;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ProductCategory> renameCategory(int id, String name) {
        List<Integer> updatedIds = jdbcTemplate.query(
                "UPDATE product_category SET name = ? WHERE id = ? RETURNING id", ID_MAPPER, name, id);
        if (updatedIds.isEmpty()) {
            return Optional.empty();
        }
        return findCategoryById(updatedIds.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public List<ProductDetails> findProducts(boolean activeOnly) {
        String query = PRODUCT_COLUMNS + " WHERE (? = FALSE OR p.active = TRUE) ORDER BY p.name, p.id";
        return jdbcTemplate.query(query, PRODUCT_MAPPER, activeOnly);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ProductDetails> findProductById(int id, boolean activeOnly) {
        String query = PRODUCT_COLUMNS + " WHERE p.id = ? AND (? = FALSE OR p.active = TRUE)";
        List<ProductDetails> products = jdbcTemplate.query(query, PRODUCT_MAPPER, id, activeOnly);
        if (products.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(products.get(0));
    }

    /** {@inheritDoc} */
    @Override
    public int createProduct(int categoryId, String name, BigDecimal price, boolean requiresKitchen) {
        Integer id = jdbcTemplate.queryForObject("INSERT INTO product "
                        + "(category_id, name, price, requires_kitchen) VALUES (?, ?, ?, ?) RETURNING id",
                Integer.class, categoryId, name, price, requiresKitchen);
        return id;
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ProductDetails> updateProduct(int id, int categoryId, String name,
            BigDecimal price, boolean requiresKitchen) {
        List<Integer> updatedIds = jdbcTemplate.query("UPDATE product SET category_id = ?, name = ?, "
                        + "price = ?, requires_kitchen = ? WHERE id = ? RETURNING id", ID_MAPPER,
                categoryId, name, price, requiresKitchen, id);
        if (updatedIds.isEmpty()) {
            return Optional.empty();
        }
        return findProductById(updatedIds.get(0), false);
    }

    /** {@inheritDoc} */
    @Override
    public Optional<ProductDetails> setProductActive(int id, boolean active) {
        List<Integer> updatedIds = jdbcTemplate.query(
                "UPDATE product SET active = ? WHERE id = ? RETURNING id", ID_MAPPER, active, id);
        if (updatedIds.isEmpty()) {
            return Optional.empty();
        }
        return findProductById(updatedIds.get(0), false);
    }
}