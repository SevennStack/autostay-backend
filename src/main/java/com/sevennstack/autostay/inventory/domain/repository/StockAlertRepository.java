package com.sevennstack.autostay.inventory.domain.repository;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.List;

/** Defines persistence reads for inventory alert history and current warnings. */
public interface StockAlertRepository {
    PageResult<StockAlert> search(InventoryQuery query);

    /** Finds unresolved alerts for a set of products in one branch. */
    List<StockAlert> findUnresolvedByBranchAndProducts(int branchId, List<Integer> productIds);
}
