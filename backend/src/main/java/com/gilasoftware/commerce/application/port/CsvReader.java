package com.gilasoftware.commerce.application.port;

import com.gilasoftware.commerce.application.model.ProductInput;
import java.util.List;

public interface CsvReader {

    List<Row> read(byte[] bytes);

    record Row(long number, String sku, ProductInput product) {
    }
}
