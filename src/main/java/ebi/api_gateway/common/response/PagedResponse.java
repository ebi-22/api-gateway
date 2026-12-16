package ebi.api_gateway.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Paged API response wrapper for collection endpoints.
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PagedResponse<T> {

    private final String status;
    private final String message;
    private final List<T> data;
    private final PaginationMeta pagination;

    @Builder.Default
    private final OffsetDateTime timestamp = OffsetDateTime.now();

    @Getter
    @Builder
    public static class PaginationMeta {
        private final int page;
        private final int size;
        private final long totalElements;
        private final int totalPages;
        private final boolean first;
        private final boolean last;
    }

    public static <T> PagedResponse<T> of(List<T> content,
                                           int page,
                                           int size,
                                           long totalElements,
                                           int totalPages) {
        PaginationMeta meta = PaginationMeta.builder()
                .page(page)
                .size(size)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .first(page == 0)
                .last(page >= totalPages - 1)
                .build();

        return PagedResponse.<T>builder()
                .status("success")
                .message("Data retrieved successfully")
                .data(content)
                .pagination(meta)
                .build();
    }
}
