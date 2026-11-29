CREATE TABLE product (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sku VARCHAR(100) NOT NULL CONSTRAINT product_sku_key UNIQUE,
    name VARCHAR(255) NOT NULL,
    description VARCHAR(2000),
    category VARCHAR(100) NOT NULL,
    price NUMERIC(19,2) NOT NULL CHECK (price > 0),
    weight_kg NUMERIC(10,3) NOT NULL CHECK (weight_kg > 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ
);

CREATE TABLE inventory (
    id UUID PRIMARY KEY,
    product_id BIGINT NOT NULL UNIQUE REFERENCES product(id),
    available_quantity INTEGER NOT NULL CHECK (available_quantity >= 0),
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE customer (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(254) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
