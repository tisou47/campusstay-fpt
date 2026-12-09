package vn.edu.fpt.campusstay.common;

import java.util.Map;

/** The single error body every API failure returns. */
public record ApiError(String code, String message, Map<String, Object> details) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, null);
    }
}
