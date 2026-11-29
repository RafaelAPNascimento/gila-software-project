package com.gilasoftware.commerce.order;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

final class CheckoutErrors {

    private CheckoutErrors() {
    }

    static ErrorResponseException validation(String field, String message) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed.");
        problem.setProperty("errors", List.of(Map.of("field", field, "message", message)));
        return new ErrorResponseException(HttpStatus.BAD_REQUEST, problem, null);
    }

    static ErrorResponseException productNotFound(long productId) {
        return productProblem(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "The product was not found.", productId);
    }

    static ErrorResponseException insufficientStock(long productId) {
        return productProblem(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", "Insufficient stock for this product.", productId);
    }

    private static ErrorResponseException productProblem(HttpStatus status, String code, String detail, long productId) {
        ProblemDetail problem = problem(status, code, detail);
        problem.setProperty("productId", productId);
        return new ErrorResponseException(status, problem, null);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty("code", code);
        return problem;
    }
}
