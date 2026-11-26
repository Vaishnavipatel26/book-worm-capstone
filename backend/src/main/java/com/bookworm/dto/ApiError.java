package com.bookworm.dto;

import java.util.List;

/** Error body returned for every failed request. Never contains stack traces or internals. */
public record ApiError(String code, String message, List<FieldIssue> details) {

    public record FieldIssue(String field, String issue) {
    }

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, List.of());
    }
}
