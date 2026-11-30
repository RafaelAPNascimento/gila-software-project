package com.gilasoftware.commerce.controller;

import com.gilasoftware.commerce.application.exception.UseCaseException;
import com.gilasoftware.commerce.application.model.ProductInput;
import com.gilasoftware.commerce.application.model.ProductPage;
import com.gilasoftware.commerce.application.model.ProductView;
import com.gilasoftware.commerce.application.service.CatalogService;
import com.gilasoftware.commerce.application.service.ProductImportService;
import com.gilasoftware.commerce.domain.model.CatalogDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping("/api/v1/products")
class ProductsController {

    private static final Set<String> CSV_MEDIA_TYPES =
            Set.of("text/csv", "application/csv", "text/plain", "application/octet-stream", "application/vnd.ms-excel");

    private final ProductImportService imports;

    private final CatalogService catalog;

    ProductsController(CatalogService catalog, ProductImportService imports) {
        this.catalog = catalog;
        this.imports = imports;
    }

    @PostMapping(consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ResponseEntity<ProductView> create(@Valid @RequestBody ProductInput request) {
        var product = catalog.create(request);
        return ResponseEntity.created(URI.create("/api/v1/products/" + product.id())).body(product);
    }

    @GetMapping(path = "/{id}", produces = APPLICATION_JSON_VALUE)
    ProductView get(@PathVariable String id) {
        return catalog.get(productId(id));
    }

    @PutMapping(path = "/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ProductView replace(@PathVariable String id, @Valid @RequestBody ReplaceProduct request) {
        return catalog.replace(productId(id), new CatalogDetails(request.name(), request.description(),
                request.category(), request.price(), request.weightKg()));
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable String id) {
        catalog.delete(productId(id));
        return ResponseEntity.noContent().build();
    }

    @GetMapping(produces = APPLICATION_JSON_VALUE)
    ProductPage list(@RequestParam Map<String, String> filters) {
        return catalog.list(CatalogQuery.from(filters));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ProductImportService.Summary upload(@RequestPart(name = "file", required = false) MultipartFile file)
            throws IOException {
        if (file == null || file.isEmpty()) {
            throw UseCaseException.invalidCsv("A nonempty CSV file is required.");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw UseCaseException.uploadTooLarge("CSV exceeds the 5 MB upload limit.");
        }
        if (file.getContentType() != null) {
            if (!supportsCsv(file.getContentType())) {
                throw UseCaseException.unsupportedMedia("Upload a CSV file.");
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
    private static long productId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException exception) {
            throw invalidId();
        }
        throw invalidId();
    }

    private static UseCaseException invalidId() {
        return UseCaseException.invalid("id", "Must be a positive 64-bit integer");
    }

    record ReplaceProduct(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 100) String category,
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
            @NotNull @Positive @Digits(integer = 7, fraction = 3) BigDecimal weightKg) {
    }
}
