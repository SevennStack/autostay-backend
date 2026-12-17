package com.sevennstack.autostay.inventory.domain.repository;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.dto.StockAlert;
import com.sevennstack.autostay.shared.domain.dto.PageResult;

public interface StockAlertRepository {
    PageResult<StockAlert> search(InventoryQuery query);
}
