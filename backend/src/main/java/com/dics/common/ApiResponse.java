package com.dics.common;

/**
 * Uniform API envelope: {@code {success, data, message}}.
 * Kept minimal for the skeleton; controllers may also return plain payloads
 * (e.g. health check) where a wrapper adds no value.
 */
public record ApiResponse<T>(boolean success, T data, String message) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, message);
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, null, message);
    }
}
