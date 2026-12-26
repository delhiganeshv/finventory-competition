package com.personalfinance.exception;

import com.personalfinance.pojo.common.FieldValidationError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidFieldException.class)
    public ResponseEntity<Object> invalidField(InvalidFieldException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Object> resourceNotFound(ResourceNotFoundException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ResponseEntity<Object> businessConflict(BusinessConflictException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> authenticationFailed(AuthenticationException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.UNAUTHORIZED, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> accessDenied(AccessDeniedException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.FORBIDDEN, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpectedException(Exception exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = switch (status.value()) {
            case 400 -> problem(status, "INVALID_REQUEST", "The request is malformed or contains invalid parameters.");
            case 401 -> problem(status, "AUTHENTICATION_REQUIRED", "Authentication is required or failed.");
            case 403 -> problem(status, "ACCESS_DENIED", "The request is not authorized or its CSRF token is invalid.");
            case 404 -> problem(status, "RESOURCE_NOT_FOUND", "The requested resource was not found.");
            case 405 -> problem(status, "METHOD_NOT_ALLOWED", "The HTTP method is not supported for this resource.");
            case 406 -> problem(status, "NOT_ACCEPTABLE", "The requested response format is not supported.");
            case 409 -> problem(status, "BUSINESS_CONFLICT", "The operation conflicts with the current resource state.");
            case 415 -> problem(status, "UNSUPPORTED_MEDIA_TYPE", "The request content type is not supported.");
            default -> status.is5xxServerError()
                    ? problem(status, "INTERNAL_ERROR", "An unexpected server error occurred.")
                    : problem(status, "REQUEST_FAILED", "The request could not be processed.");
        };

        if (status.is5xxServerError()) {
            // Exception messages may contain SQL or private request values.
            log.error("API request failed with {}", exception.getClass().getSimpleName());
        } else if (exception instanceof InvalidFieldException invalid) {
            problem = validationProblem(status, List.of(new FieldValidationError(invalid.field(), "INVALID_VALUE")));
        } else if (exception instanceof MethodArgumentNotValidException invalid) {
            problem = validationProblem(status, invalid.getBindingResult().getFieldErrors().stream()
                    .map(GlobalExceptionHandler::fieldError).toList());
        } else if (exception instanceof HandlerMethodValidationException invalid) {
            List<FieldValidationError> errors = new ArrayList<>();
            for (var result : invalid.getParameterValidationResults()) {
                for (var error : result.getResolvableErrors()) {
                    if (error instanceof FieldError field) {
                        errors.add(fieldError(field));
                    } else {
                        errors.add(new FieldValidationError(result.getMethodParameter().getParameterName(),
                                "INVALID_VALUE"));
                    }
                }
            }
            problem = validationProblem(status, errors);
        } else if (exception instanceof MethodArgumentTypeMismatchException invalid) {
            problem.setProperty("errors", List.of(new FieldValidationError(invalid.getName(), "INVALID_VALUE")));
        } else if (exception instanceof MissingServletRequestParameterException missing) {
            problem.setProperty("errors", List.of(new FieldValidationError(missing.getParameterName(), "REQUIRED")));
        }

        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.handleExceptionInternal(exception, problem, responseHeaders, status, request);
    }

    private static FieldValidationError fieldError(FieldError error) {
        return new FieldValidationError(error.getField(), "INVALID_VALUE");
    }

    private static ProblemDetail validationProblem(HttpStatusCode status, List<FieldValidationError> errors) {
        ProblemDetail problem = problem(status, "VALIDATION_FAILED", "Request validation failed.");
        problem.setProperty("errors", errors.stream().distinct().toList());
        return problem;
    }

    private static ProblemDetail problem(HttpStatusCode status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
