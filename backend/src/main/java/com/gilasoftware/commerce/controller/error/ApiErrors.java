package com.gilasoftware.commerce.controller.error;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiErrors extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(UseCaseException.class)
    ProblemDetail useCaseError(UseCaseException exception, HttpServletRequest request) {
        int status = switch (exception.error()) {
            case VALIDATION_ERROR, INVALID_CSV -> 400;
            case PRODUCT_NOT_FOUND -> 404;
            case INSUFFICIENT_STOCK, SKU_ALREADY_EXISTS -> 409;
            case UPLOAD_TOO_LARGE -> 413;
            case UNSUPPORTED_MEDIA_TYPE -> 415;
        };
        ProblemDetail problem = problem(status, exception.error().name(), exception.getMessage());
        problem.setInstance(URI.create(request.getRequestURI()));
        if (exception.field() != null) {
            problem.setProperty("errors", List.of(new FieldIssue(exception.field(), exception.fieldMessage())));
        }
        if (exception.productId() != null) {
            problem.setProperty("productId", exception.productId());
        }
        return problem;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(400, "VALIDATION_ERROR", "Request validation failed.");
        problem.setProperty("errors", exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldIssue(error.getField(), error.getDefaultMessage())).toList());
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(400, "VALIDATION_ERROR", "Invalid JSON request body.");
        problem.setProperty("errors", List.of(new FieldIssue("body", "Invalid JSON request body.")));
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(exception, problem(415, "UNSUPPORTED_MEDIA_TYPE", "Unsupported request media type."),
                headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(exception, problem(413, "UPLOAD_TOO_LARGE", "CSV exceeds the 5 MB upload limit."),
                headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (body instanceof ProblemDetail problem && problem.getInstance() == null
                && request instanceof ServletWebRequest servletRequest) {
            problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception exception, HttpServletRequest request) {
        log.error("Unexpected request failure", exception);
        ProblemDetail problem = problem(500, "INTERNAL_ERROR", "An unexpected error occurred.");
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }

    private static ProblemDetail problem(int status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty("code", code);
        return problem;
    }

    record FieldIssue(String field, String message) {
    }
}
