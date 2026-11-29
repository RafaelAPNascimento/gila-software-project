CREATE TABLE import_error (
    id UUID PRIMARY KEY,
    import_id UUID NOT NULL,
    row_number BIGINT NOT NULL CHECK (row_number >= 2),
    sku TEXT,
    error_type VARCHAR(32) NOT NULL,
    error_message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
