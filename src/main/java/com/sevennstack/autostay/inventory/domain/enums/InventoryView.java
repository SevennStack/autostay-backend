package com.sevennstack.autostay.inventory.domain.enums;

import java.util.Set;

public enum InventoryView {
    STOCK("productName", Set.of("productId", "productName", "stock", "minimumStock")),
    MOVEMENTS("movedAt", Set.of("id", "movedAt", "quantity", "productName")),
    ALERTS("createdAt", Set.of("id", "createdAt", "stock", "productName"));

    private final String defaultSort;
    private final Set<String> sorts;

    InventoryView(String defaultSort, Set<String> sorts) {
        this.defaultSort = defaultSort;
        this.sorts = sorts;
    }

    public String defaultSort() { return defaultSort; }
    public boolean supportsSort(String sort) { return sorts.contains(sort); }
}
