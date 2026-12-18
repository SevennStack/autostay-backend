package com.sevennstack.autostay.shared.infrastructure.http;

import com.sevennstack.autostay.identity.domain.exception.AuthenticationFailedException;
import com.sevennstack.autostay.shared.infrastructure.http.dto.ApiError;
import com.sevennstack.autostay.shared.domain.exception.BusinessException;
import com.sevennstack.autostay.shared.domain.exception.InvalidRequestException;
import com.sevennstack.autostay.shared.domain.exception.ResourceNotFoundException;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiError> businessError(BusinessException exception) {
        int status = switch (exception) {
            case InvalidRequestException ignored -> 400;
            case ForbiddenException ignored -> 403;
            case ResourceNotFoundException ignored -> 404;
            case ConflictException ignored -> 409;
            default -> 500;
        };
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(new ApiError(exception.getCode()));
    }

    @ExceptionHandler(AuthenticationFailedException.class)
    public ResponseEntity<ApiError> invalidCredentials() {
        return ResponseEntity.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError("invalid_credentials"));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            HandlerMethodValidationException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(new ApiError("invalid_request"));
    }

    // Two transactions changed the same row (e.g. two receptionists assigning one room): the loser is rolled back
    // and gets a clear conflict instead of an unhandled error that ends as 401 on /error.
    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<ApiError> concurrentUpdate() {
        return ResponseEntity.status(409).contentType(MediaType.APPLICATION_JSON).body(new ApiError("concurrent_update"));
    }

}
