package vn.edu.fpt.campusstay.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiError> business(BusinessException e) {
        return ResponseEntity.status(e.status()).body(new ApiError(e.code(), e.getMessage(), e.details()));
    }

    private static final ApiError DUPLICATE_CODE = ApiError.of("DUPLICATE_CODE", "Mã này đã được dùng");

    private static final ApiError PAST_FIGURES_IN_USE = ApiError.of("IN_USE",
            "Loại phòng có trong số liệu kỳ cũ nên không xóa được; hãy chuyển sang vô hiệu hóa");

    // Same codes as the services' own sequential checks, for the loser of a race that slipped past them.
    private static final Map<String, ApiError> CONSTRAINT_ERRORS = Map.ofEntries(
            Map.entry("ux_applications_student_term", ApiError.of("ALREADY_APPLIED", "Bạn đã có đơn đăng ký đang hoạt động trong kỳ này")),
            Map.entry("ux_applications_renewal_bed", ApiError.of("RENEWAL_BED_UNAVAILABLE", "Giường này đã có người giữ trong kỳ mới")),
            Map.entry("ux_bookings_bed_term", ApiError.of("BED_TAKEN", "Giường này đã có người trong kỳ")),
            Map.entry("buildings_code_key", DUPLICATE_CODE),
            Map.entry("room_types_code_key", DUPLICATE_CODE),
            Map.entry("survey_questions_code_key", DUPLICATE_CODE),
            Map.entry("inspection_items_code_key", DUPLICATE_CODE),
            Map.entry("rooms_building_id_room_number_key", ApiError.of("DUPLICATE_ROOM_NUMBER", "Số phòng đã tồn tại trong tòa")),
            Map.entry("ux_rooms_building_number_ci", ApiError.of("DUPLICATE_ROOM_NUMBER", "Số phòng đã tồn tại trong tòa")),
            Map.entry("maintenance_requests_room_id_fkey", ApiError.of("IN_USE", "Phòng có phiếu sửa chữa nên không xóa được; hãy chuyển phòng sang ngừng hoạt động")),
            Map.entry("check_schedules_building_id_fkey", ApiError.of("IN_USE", "Tòa nhà có lịch kiểm tra phòng nên không xóa được; hãy chuyển sang vô hiệu hóa")),
            Map.entry("uq_users_email", ApiError.of("DUPLICATE_EMAIL", "Email này đã thuộc về tài khoản khác")),
            Map.entry("students_student_code_key", ApiError.of("DUPLICATE_STUDENT_CODE", "MSSV này đã tồn tại")),
            Map.entry("past_term_rooms_room_type_id_fkey", PAST_FIGURES_IN_USE),
            Map.entry("term_beds_room_type_id_fkey", PAST_FIGURES_IN_USE),
            Map.entry("past_terms_season_year_key", ApiError.of("PAST_TERM_EXISTS", "Kỳ này đã được nhập")));

    /**
     * The database's last line of defence (partial unique indexes, foreign keys) caught a race the service checks
     * missed. Known constraints get their business code; anything else is still a 409, never a 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException e) {
        String cause = String.valueOf(e.getMostSpecificCause().getMessage());
        log.info("Integrity violation answered with 409: {}", cause);
        ApiError body = CONSTRAINT_ERRORS.entrySet().stream().filter(c -> cause.contains("\"" + c.getKey() + "\""))
                .map(Map.Entry::getValue).findFirst()
                .orElse(ApiError.of("CONFLICT", "Dữ liệu vừa bị thay đổi bởi thao tác khác, vui lòng tải lại và thử lại"));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalid(MethodArgumentNotValidException e) {
        Map<String, Object> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", "Dữ liệu không hợp lệ", fields));
    }

    // Constraints on list elements (List<@NotNull @Valid X>) are reported here, not as MethodArgumentNotValidException.
    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiError> invalidElements(HandlerMethodValidationException e) {
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "Dữ liệu không hợp lệ"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "Dữ liệu gửi lên không đọc được"));
    }

    // Bad enum/number/id in a query parameter or path variable.
    @ExceptionHandler(TypeMismatchException.class)
    ResponseEntity<ApiError> typeMismatch(TypeMismatchException e) {
        return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "Tham số không hợp lệ: " + e.getPropertyName()));
    }

    // The servlet container rejects the upload before it reaches the import service.
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> uploadTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.unprocessableContent().body(ApiError.of("INVALID_FILE", "File vượt quá 5 MB"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiError> notFound(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiError.of("NOT_FOUND", "Không tìm thấy"));
    }

    // Let Spring Security's own handlers render these (401/403) instead of the catch-all below.
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void security(RuntimeException e) {
        throw e;
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception e) {
        // Spring's own 4xx (wrong method, wrong content type...) keep their status.
        if (e instanceof ErrorResponse er && er.getStatusCode().is4xxClientError()) {
            int status = er.getStatusCode().value();
            log.debug("Client error {}", status, e);
            return ResponseEntity.status(status).body(ApiError.of("HTTP_" + status, "Yêu cầu không hợp lệ"));
        }
        log.error("Unhandled error", e);
        return ResponseEntity.internalServerError().body(ApiError.of("INTERNAL_ERROR", "Đã có lỗi xảy ra, vui lòng thử lại"));
    }
}
