package com.skillherdbe.global.exception;

import com.skillherdbe.global.response.GlobalResponse;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** 서비스에서 정의한 예외를 해당 오류 코드와 HTTP 상태로 반환한다. */
    @ExceptionHandler(CustomException.class)
    public ResponseEntity<GlobalResponse<Void>> handleCustomException(CustomException exception) {
        return errorResponse(exception.getErrorCode());
    }

    /** 요청 객체의 검증이 실패하면 필드와 객체별 오류 메시지를 400 응답에 담는다. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage()));
        for (ObjectError globalError : exception.getBindingResult().getGlobalErrors()) {
            errors.putIfAbsent(globalError.getObjectName(), globalError.getDefaultMessage());
        }
        return new ResponseEntity<>(GlobalResponse.error(CommonErrorCode.INVALID_REQUEST, errors), headers, status);
    }

    /** Spring MVC 표준 예외를 공통 오류 형식으로 변환하고, 5xx 오류는 로그에 기록한다. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        if (status.is5xxServerError()) {
            log.error("HTTP 요청 처리에 실패했습니다.", exception);
        }
        return new ResponseEntity<>(GlobalResponse.error(CommonErrorCode.fromStatus(status)), headers, status);
    }

    /** 제약 조건을 위반한 항목의 경로와 메시지를 400 응답에 담는다. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<GlobalResponse<Map<String, String>>> handleConstraintViolation(
            ConstraintViolationException exception
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getConstraintViolations().forEach(violation ->
                errors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage()));
        return ResponseEntity.badRequest().body(GlobalResponse.error(CommonErrorCode.INVALID_REQUEST, errors));
    }

    /** 사용자 인증에 실패하면 401 응답을 반환한다. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<GlobalResponse<Void>> handleAuthenticationException(AuthenticationException exception) {
        return errorResponse(CommonErrorCode.UNAUTHORIZED);
    }

    /** 요청한 작업을 수행할 권한이 없으면 403 응답을 반환한다. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<GlobalResponse<Void>> handleAccessDeniedException(AccessDeniedException exception) {
        return errorResponse(CommonErrorCode.FORBIDDEN);
    }

    /** 데이터베이스 무결성 제약을 위반하면 409 응답을 반환한다. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<GlobalResponse<Void>> handleDataIntegrityViolation(DataIntegrityViolationException exception) {
        return errorResponse(CommonErrorCode.CONFLICT);
    }

    /** 별도 처리기가 없는 예외는 로그에 기록하고 500 응답을 반환한다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<GlobalResponse<Void>> handleUnexpectedException(Exception exception) {
        log.error("처리되지 않은 예외가 발생했습니다.", exception);
        return errorResponse(CommonErrorCode.INTERNAL_SERVER_ERROR);
    }

    /** 오류 코드에 정의된 HTTP 상태로 데이터 없는 공통 오류 응답을 생성한다. */
    private ResponseEntity<GlobalResponse<Void>> errorResponse(ErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getStatus()).body(GlobalResponse.error(errorCode));
    }
}
