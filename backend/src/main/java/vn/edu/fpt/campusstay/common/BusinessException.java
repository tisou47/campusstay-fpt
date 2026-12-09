package vn.edu.fpt.campusstay.common;

import org.springframework.http.HttpStatus;

/** A business rule was violated; rendered as {@link ApiError} with the given status and code. */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
