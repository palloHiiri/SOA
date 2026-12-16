package com.fuzis.railbooking.schedule.exception;

import com.fuzis.railbooking.common.dto.ApiErrorResponse;
import com.fuzis.railbooking.common.dto.ApiFieldError;
import jakarta.validation.ConstraintViolationException;
import java.util.Comparator;
import java.util.List;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiErrorResponse> invalidBody(
    MethodArgumentNotValidException exception
  ) {
    List<ApiFieldError> errors = exception
      .getBindingResult()
      .getFieldErrors()
      .stream()
      .map(this::fieldError)
      .sorted(Comparator.comparing(ApiFieldError::getField))
      .toList();
    return ResponseEntity.badRequest().body(
      new ApiErrorResponse("Request validation failed", errors)
    );
  }

  @ExceptionHandler({
    HandlerMethodValidationException.class,
    MethodArgumentTypeMismatchException.class,
    HttpMessageNotReadableException.class,
    ConstraintViolationException.class,
  })
  public ResponseEntity<ApiErrorResponse> invalidRequest(Exception exception) {
    return ResponseEntity.badRequest().body(
      new ApiErrorResponse("Request is invalid", List.of())
    );
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ApiErrorResponse> dataConflict(
    DataIntegrityViolationException exception
  ) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(
      new ApiErrorResponse("Request conflicts with existing data", List.of())
    );
  }

  @ExceptionHandler(ConcurrencyFailureException.class)
  public ResponseEntity<ApiErrorResponse> concurrentUpdate(
    ConcurrencyFailureException exception
  ) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(
      new ApiErrorResponse("Concurrent update; retry the request", List.of())
    );
  }

  @ExceptionHandler(org.hibernate.exception.ConstraintViolationException.class)
  public ResponseEntity<ApiErrorResponse> databaseConstraint(
    org.hibernate.exception.ConstraintViolationException exception
  ) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(
      new ApiErrorResponse("Request conflicts with existing data", List.of())
    );
  }

  @ExceptionHandler(
    org.springframework.web.server.ResponseStatusException.class
  )
  public ResponseEntity<ApiErrorResponse> statusError(
    org.springframework.web.server.ResponseStatusException exception
  ) {
    return ResponseEntity.status(exception.getStatusCode()).body(
      new ApiErrorResponse(
        exception.getReason() == null
          ? "Ошибка запроса"
          : exception.getReason(),
        List.of()
      )
    );
  }

  private ApiFieldError fieldError(FieldError error) {
    String message = error.getDefaultMessage();
    return new ApiFieldError(
      error.getField(),
      message == null ? "Invalid value" : message
    );
  }
}
