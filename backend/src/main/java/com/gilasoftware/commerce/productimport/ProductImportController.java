package com.gilasoftware.commerce.productimport;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class ProductImportController {

    private static final Set<String> CSV_MEDIA_TYPES =
            Set.of("text/csv", "application/csv", "text/plain", "application/octet-stream", "application/vnd.ms-excel");

    private final ProductImportService imports;

    ProductImportController(ProductImportService imports) {
        this.imports = imports;
    }

    @PostMapping(path = "/api/v1/products/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ProductImportService.Summary upload(@RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        if (file == null || file.isEmpty()) {
            throw ProductImportService.problem(400, "INVALID_CSV", "A nonempty CSV file is required.");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw ProductImportService.problem(413, "UPLOAD_TOO_LARGE", "CSV exceeds the 5 MB upload limit.");
        }
        if (file.getContentType() != null) {
            if (!supportsCsv(file.getContentType())) {
                throw ProductImportService.problem(415, "UNSUPPORTED_MEDIA_TYPE", "Upload a CSV file.");
            }
        }
        return imports.importCsv(file.getBytes());
    }

    private static boolean supportsCsv(String contentType) {
        try {
            MediaType media = MediaType.parseMediaType(contentType);
            return CSV_MEDIA_TYPES.contains((media.getType() + "/" + media.getSubtype()).toLowerCase(Locale.ROOT));
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }
}
