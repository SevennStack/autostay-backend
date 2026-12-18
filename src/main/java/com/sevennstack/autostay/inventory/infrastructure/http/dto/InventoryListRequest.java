package com.sevennstack.autostay.inventory.infrastructure.http.dto;

import com.sevennstack.autostay.inventory.domain.dto.InventoryQuery;
import com.sevennstack.autostay.inventory.domain.enums.InventoryDirection;
import com.sevennstack.autostay.inventory.domain.enums.InventoryView;
import com.sevennstack.autostay.inventory.domain.enums.MovementType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;

public record InventoryListRequest(
        @Positive @Schema(description = "Defaults to the actor's branch; required for an actor without one") Integer branchId,
        @Positive Integer productId,
        @Size(max = 100) @Schema(description = "Literal case-insensitive product name substring") String q,
        @Schema(description = "Stock list only: stock strictly below minimum, or its complement") Boolean lowStock,
        @Schema(description = "Alerts only; omit to include all alert history") Boolean resolved,
        @Schema(description = "Movements only") MovementType type,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Schema(description = "Movements/alerts: inclusive UTC lower bound") Instant from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) @Schema(description = "Movements/alerts: exclusive UTC upper bound") Instant until,
        @Min(0) @Schema(defaultValue = "0") Integer page,
        @Min(1) @Max(100) @Schema(defaultValue = "20") Integer size,
        @Schema(description = "Stock: productId/productName/stock/minimumStock; movements: id/movedAt/quantity/productName; alerts: id/createdAt/stock/productName") String sort,
        @Schema(defaultValue = "ASC") InventoryDirection direction) {
    public InventoryQuery toQuery(InventoryView view) {
        return new InventoryQuery(view, branchId, productId, q, lowStock, resolved, type, from, until,
                page == null ? 0 : page, size == null ? 20 : size, sort == null ? view.defaultSort() : sort,
                direction == null ? InventoryDirection.ASC : direction);
    }
}
