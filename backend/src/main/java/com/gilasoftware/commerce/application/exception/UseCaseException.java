package com.gilasoftware.commerce.application.exception;

public final class UseCaseException extends RuntimeException {

    private final UseCaseError error;
    private final String field;
    private final String fieldMessage;
    private final Long productId;

    private UseCaseException(UseCaseError error, String detail, String field, String fieldMessage, Long productId) {
        super(detail);
        this.error = error;
        this.field = field;
        this.fieldMessage = fieldMessage;
        this.productId = productId;
    }

    public UseCaseError error() {
        return error;
    }

    public String field() {
        return field;
    }

    public String fieldMessage() {
        return fieldMessage;
    }

    public Long productId() {
        return productId;
    }

    public static UseCaseException invalid(String field, String detail) {
        return new UseCaseException(UseCaseError.VALIDATION_ERROR, detail, field, detail, null);
    }

    public static UseCaseException checkoutValidation(String field, String message) {
        return new UseCaseException(UseCaseError.VALIDATION_ERROR, "Request validation failed.", field, message, null);
    }

    public static UseCaseException productNotFound() {
        return productNotFound(null);
    }

    public static UseCaseException productNotFound(Long productId) {
        return new UseCaseException(UseCaseError.PRODUCT_NOT_FOUND, "The product was not found.", null, null, productId);
    }

    public static UseCaseException insufficientStock(long productId) {
        return new UseCaseException(UseCaseError.INSUFFICIENT_STOCK, "Insufficient stock for this product.",
                null, null, productId);
    }

    public static UseCaseException skuAlreadyExists() {
        return failure(UseCaseError.SKU_ALREADY_EXISTS, "The SKU is already reserved.");
    }

    public static UseCaseException invalidCsv(String detail) {
        return failure(UseCaseError.INVALID_CSV, detail);
    }

    public static UseCaseException uploadTooLarge(String detail) {
        return failure(UseCaseError.UPLOAD_TOO_LARGE, detail);
    }

    public static UseCaseException unsupportedMedia(String detail) {
        return failure(UseCaseError.UNSUPPORTED_MEDIA_TYPE, detail);
    }

    private static UseCaseException failure(UseCaseError error, String detail) {
        return new UseCaseException(error, detail, null, null, null);
    }
}
