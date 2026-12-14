package com.sevennstack.autostay.shared.infrastructure.http.dto;

import com.sevennstack.autostay.shared.domain.dto.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PageResponse<T>(List<T> content,
        @Schema(description = "Zero-based page index", example = "0") int page,
        @Schema(description = "Requested page size, up to 100", example = "20") int size,
        @Schema(description = "Total records matching all filters") long totalElements,
        long totalPages, boolean first, boolean last) {
    public static <T> PageResponse<T> from(PageResult<T> result) {
        long totalPages = (result.totalElements() + result.size() - 1) / result.size();
        return new PageResponse<>(result.content(), result.page(), result.size(), result.totalElements(),
                totalPages, result.page() == 0, (long) result.page() + 1 >= totalPages);
    }
}
