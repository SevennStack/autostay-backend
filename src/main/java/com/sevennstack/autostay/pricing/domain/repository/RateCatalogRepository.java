package com.sevennstack.autostay.pricing.domain.repository;

import com.sevennstack.autostay.pricing.domain.dto.RateCatalogEntry;
import com.sevennstack.autostay.pricing.domain.dto.RateCatalogQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;

public interface RateCatalogRepository {
    PageResult<RateCatalogEntry> search(RateCatalogQuery query);
}
