/*
 * This file is part of simrail-tools-backend, licensed under the MIT License (MIT).
 *
 * Copyright (c) 2024-present Pasqual Koschmieder and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package tools.simrail.backend.api.error;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.simrail.backend.api.generated.openapi.model.ErrorCode;
import tools.simrail.backend.api.generated.openapi.model.ValidationError;

/**
 * Converts all errors into problem details with an error code. Errors of the application are thrown as
 * {@link ApiErrorException} and carry their own code, invalid requests get the code {@code INVALID_REQUEST} and the
 * list of invalid parameters, unknown routes get {@code NOT_FOUND} and unexpected errors {@code INTERNAL_ERROR}.
 */
@Order(0)
@RestControllerAdvice
final class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

  private static final String ERRORS_PROPERTY = "errors";
  private static final String DEFAULT_VALIDATION_MESSAGE = "invalid value";

  /**
   * Get the error code that is used for a problem detail without explicit error code, based on its status.
   *
   * @param status the status of the problem detail.
   * @return the error code to use for problem details with the given status.
   */
  private static @NonNull ErrorCode defaultErrorCode(@NonNull HttpStatusCode status) {
    if (status.value() == HttpStatus.NOT_FOUND.value()) {
      return ErrorCode.NOT_FOUND;
    }

    return status.is4xxClientError() ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
  }

  /**
   * Marks the given problem detail as invalid request that was caused by the given validation errors.
   *
   * @param problemDetail    the problem detail to mark.
   * @param validationErrors the validation errors that caused the problem.
   * @return the given problem detail, for chaining.
   */
  private static @NonNull ProblemDetail invalidRequest(
    @NonNull ProblemDetail problemDetail,
    @NonNull List<ValidationError> validationErrors
  ) {
    problemDetail.setProperty(ApiErrorException.CODE_PROPERTY, ErrorCode.INVALID_REQUEST);
    problemDetail.setProperty(ERRORS_PROPERTY, validationErrors);
    return problemDetail;
  }

  /**
   * Creates a validation error for the given field with the message of the given error, if it has one.
   *
   * @param field the name of the invalid field or parameter.
   * @param error the error that describes why the field is invalid.
   * @return a validation error for the given field.
   */
  private static @NonNull ValidationError validationError(
    @NonNull String field,
    @Nullable MessageSourceResolvable error
  ) {
    var message = error == null ? null : error.getDefaultMessage();
    return new ValidationError(field, Objects.requireNonNullElse(message, DEFAULT_VALIDATION_MESSAGE));
  }

  /**
   * Collects the validation errors of a single method parameter. Errors of a request body are reported per field of the
   * body, errors of simple parameters are reported for the parameter name.
   *
   * @param result the validation result of the parameter.
   * @return the validation errors of the parameter.
   */
  private static @NonNull List<ValidationError> validationErrors(@NonNull ParameterValidationResult result) {
    if (result instanceof ParameterErrors parameterErrors && parameterErrors.hasFieldErrors()) {
      return parameterErrors.getFieldErrors().stream()
        .map(fieldError -> validationError(fieldError.getField(), fieldError))
        .toList();
    }

    var parameterName = Objects.requireNonNullElse(result.getMethodParameter().getParameterName(), "unknown");
    return result.getResolvableErrors().stream().map(error -> validationError(parameterName, error)).toList();
  }

  /**
   * Handles errors that are not handled anywhere else, these are always unexpected errors on our side.
   */
  @ExceptionHandler(Exception.class)
  public @Nullable ResponseEntity<Object> handleUnexpectedException(
    @NonNull Exception exception,
    @NonNull WebRequest request
  ) {
    LOGGER.error("Unexpected error while handling request {}", request.getDescription(false), exception);
    var status = HttpStatus.INTERNAL_SERVER_ERROR;
    var problemDetail = ProblemDetail.forStatusAndDetail(status, "An unexpected error occurred");
    return this.handleExceptionInternal(exception, problemDetail, new HttpHeaders(), status, request);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
    @NonNull MethodArgumentNotValidException exception,
    @NonNull HttpHeaders headers,
    @NonNull HttpStatusCode status,
    @NonNull WebRequest request
  ) {
    var bindingResult = exception.getBindingResult();
    var validationErrors = new ArrayList<ValidationError>();
    for (var fieldError : bindingResult.getFieldErrors()) {
      validationErrors.add(validationError(fieldError.getField(), fieldError));
    }
    for (var globalError : bindingResult.getGlobalErrors()) {
      validationErrors.add(validationError(globalError.getObjectName(), globalError));
    }

    var problemDetail = invalidRequest(exception.getBody(), validationErrors);
    return this.handleExceptionInternal(exception, problemDetail, headers, status, request);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException(
    @NonNull HandlerMethodValidationException exception,
    @NonNull HttpHeaders headers,
    @NonNull HttpStatusCode status,
    @NonNull WebRequest request
  ) {
    var validationErrors = exception.getParameterValidationResults().stream()
      .flatMap(result -> validationErrors(result).stream())
      .toList();
    var problemDetail = invalidRequest(exception.getBody(), validationErrors);
    return this.handleExceptionInternal(exception, problemDetail, headers, status, request);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  protected @Nullable ResponseEntity<Object> handleMissingServletRequestParameter(
    @NonNull MissingServletRequestParameterException exception,
    @NonNull HttpHeaders headers,
    @NonNull HttpStatusCode status,
    @NonNull WebRequest request
  ) {
    var validationError = new ValidationError(exception.getParameterName(), "must be present");
    var problemDetail = invalidRequest(exception.getBody(), List.of(validationError));
    return this.handleExceptionInternal(exception, problemDetail, headers, status, request);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  protected @Nullable ResponseEntity<Object> handleTypeMismatch(
    @NonNull TypeMismatchException exception,
    @NonNull HttpHeaders headers,
    @NonNull HttpStatusCode status,
    @NonNull WebRequest request
  ) {
    var parameterName = exception instanceof MethodArgumentTypeMismatchException mismatch
      ? mismatch.getName()
      : Objects.requireNonNullElse(exception.getPropertyName(), "unknown");
    var problemDetail = ProblemDetail.forStatusAndDetail(status, "Invalid value for parameter '" + parameterName + "'");
    var validationError = new ValidationError(parameterName, "has an invalid format");
    invalidRequest(problemDetail, List.of(validationError));
    return this.handleExceptionInternal(exception, problemDetail, headers, status, request);
  }

  /**
   * {@inheritDoc}
   */
  @Override
  protected @NonNull ResponseEntity<Object> createResponseEntity(
    @Nullable Object body,
    @NonNull HttpHeaders headers,
    @NonNull HttpStatusCode statusCode,
    @NonNull WebRequest request
  ) {
    if (body instanceof ProblemDetail problemDetail) {
      var properties = problemDetail.getProperties();
      if (properties == null || !properties.containsKey(ApiErrorException.CODE_PROPERTY)) {
        problemDetail.setProperty(ApiErrorException.CODE_PROPERTY, defaultErrorCode(statusCode));
      }
    }

    return super.createResponseEntity(body, headers, statusCode, request);
  }
}
