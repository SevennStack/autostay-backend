package com.sevennstack.autostay.inventory.infrastructure.db;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.enums.InventoryView;
import java.util.ArrayList;
import java.util.List;

/** Shared, parameterized collection predicates. Identifiers only come from allowlists. */
record InventorySqlQuery(String where, String order, List<Object> parameters) {
    static InventorySqlQuery from(InventoryQuery query) {
        var where = new StringBuilder(" WHERE x.branch_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(query.branchId());
        if (query.productId() != null) {
            where.append(" AND x.product_id = ?");
            parameters.add(query.productId());
        }
        if (query.q() != null) {
            where.append(" AND p.name ILIKE ? ESCAPE '!'");
            parameters.add("%" + query.q().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        if (query.lowStock() != null) {
            where.append(query.lowStock() ? " AND x.stock < x.minimum_stock" : " AND x.stock >= x.minimum_stock");
        }
        if (query.resolved() != null) {
            where.append(" AND x.resolved = ?");
            parameters.add(query.resolved());
        }
        if (query.type() != null) {
            where.append(" AND x.type = ?");
            parameters.add(query.type().name());
        }
        String dateColumn = query.view() == InventoryView.MOVEMENTS ? "x.moved_at" : "x.created_at";
        if (query.from() != null) {
            where.append(" AND ").append(dateColumn).append(" >= ?");
            parameters.add(java.sql.Timestamp.from(query.from()));
        }
        if (query.until() != null) {
            where.append(" AND ").append(dateColumn).append(" < ?");
            parameters.add(java.sql.Timestamp.from(query.until()));
        }
        String sort = switch (query.sort()) {
            case "productId" -> "x.product_id";
            case "productName" -> "p.name";
            case "stock" -> "x.stock";
            case "minimumStock" -> "x.minimum_stock";
            case "id" -> "x.id";
            case "movedAt" -> "x.moved_at";
            case "createdAt" -> "x.created_at";
            case "quantity" -> "x.quantity";
            default -> throw new IllegalArgumentException("Unsupported inventory sort");
        };
        String tieBreaker = query.view() == InventoryView.STOCK ? "x.product_id" : "x.id";
        String order = " ORDER BY " + sort + " " + query.direction().name();
        if (!sort.equals(tieBreaker)) order += ", " + tieBreaker + " " + query.direction().name();
        return new InventorySqlQuery(where.toString(), order, parameters);
    }

    Object[] countParameters() { return parameters.toArray(); }

    Object[] pageParameters(InventoryQuery query) {
        List<Object> page = new ArrayList<>(parameters);
        page.add(query.size());
        page.add(query.offset());
        return page.toArray();
    }
}
