package com.relaydesk.common.web;

import com.relaydesk.common.error.BusinessException;
import com.relaydesk.common.error.ErrorKind;
import com.relaydesk.common.web.dto.ErrorResponse;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> business(BusinessException e) {
        return ResponseEntity.status(toStatus(e.getError().kind()))
                .body(new ErrorResponse(e.getError().name(), e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(ErrorKind.INVALID.name(), e.getMessage()));
    }

    /** 거절된 입력값(비밀번호 등)은 응답에 싣지 않고 필드 이름만 알려 줍니다. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> invalidRequest(MethodArgumentNotValidException e) {
        String fields = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField)
                .distinct()
                .sorted()
                .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest()
                .body(new ErrorResponse(ErrorKind.INVALID.name(), "요청 값이 올바르지 않습니다: " + fields));
    }

    /** 숫자가 아닌 size 같은 값은 응답에 싣지 않고 파라미터 이름만 알려 줍니다. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> typeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse(ErrorKind.INVALID.name(), "요청 값이 올바르지 않습니다: " + e.getName()));
    }

    private static HttpStatus toStatus(ErrorKind kind) {
        return switch (kind) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED; // INVALID_CREDENTIALS, REFRESH_TOKEN_INVALID
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case TOO_MANY_REQUESTS -> HttpStatus.TOO_MANY_REQUESTS;
            case EXTERNAL -> HttpStatus.BAD_GATEWAY;
        };
    }
}
