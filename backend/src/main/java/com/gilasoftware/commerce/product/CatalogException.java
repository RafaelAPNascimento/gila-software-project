package com.gilasoftware.commerce.product;

class CatalogException extends RuntimeException {

    final int status;
    final String code;
    final String field;

    CatalogException(int status, String code, String detail) {
        this(status, code, detail, null);
    }

    private CatalogException(int status, String code, String detail, String field) {
        super(detail);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    static CatalogException invalid(String field, String detail) {
        return new CatalogException(400, "VALIDATION_ERROR", detail, field);
    }

    static CatalogException notFound() {
        return new CatalogException(404, "PRODUCT_NOT_FOUND", "The product was not found.");
    }
}
