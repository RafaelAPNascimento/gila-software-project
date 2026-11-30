package com.gilasoftware.commerce.infrastructure.csv;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.ProductInput;
import com.gilasoftware.commerce.application.port.CsvReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

@Component
class CommonsCsvReader implements CsvReader {

    private static final Set<String> HEADERS = Set.of("name", "sku", "description", "category", "price", "stock", "weight_kg");
    private static final CSVFormat CSV = CSVFormat.RFC4180.builder().setIgnoreEmptyLines(true).get();
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)");

    @Override
    public List<Row> read(byte[] bytes) {
        List<CSVRecord> records = parse(bytes);
        List<String> columns = records.getFirst().toList();
        return records.subList(1, records.size()).stream()
                .map(record -> new Row(record.getRecordNumber(), value(record, columns, "sku"),
                        record.size() == columns.size() ? input(record, columns) : null))
                .toList();
    }

    private static List<CSVRecord> parse(byte[] bytes) {
        List<CSVRecord> records;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1);
            }
            try (var parser = CSV.parse(new StringReader(text))) {
                records = parser.getRecords();
            }
        } catch (IOException | UncheckedIOException exception) {
            throw UseCaseException.invalidCsv("The file contains invalid UTF-8 or malformed CSV.");
        }
        if (records.size() < 2) {
            throw UseCaseException.invalidCsv("The CSV must have a header and at least one data record.");
        }
        List<String> headers = records.getFirst().toList();
        if (headers.size() != HEADERS.size() || !new HashSet<>(headers).equals(HEADERS)) {
            throw UseCaseException.invalidCsv("The CSV must contain each of the seven required headers exactly once.");
        }
        return records;
    }

    private static ProductInput input(CSVRecord row, List<String> columns) {
        String description = value(row, columns, "description");
        return new ProductInput(value(row, columns, "name"), value(row, columns, "sku"),
                description.isBlank() ? null : description, value(row, columns, "category"),
                decimal(value(row, columns, "price")), integer(value(row, columns, "stock")),
                decimal(value(row, columns, "weight_kg")));
    }

    private static String value(CSVRecord record, List<String> columns, String column) {
        int index = columns.indexOf(column);
        return index < record.size() ? record.get(index) : "";
    }

    private static BigDecimal decimal(String input) {
        String value = input.strip();
        return DECIMAL.matcher(value).matches() ? new BigDecimal(value) : null;
    }

    private static Integer integer(String input) {
        try {
            return Integer.valueOf(input.strip());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

}
