package com.gilasoftware.commerce.product;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping("/api/v1/products")
class CatalogController {

    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @PostMapping(consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ResponseEntity<ProductResponse> create(@Valid @RequestBody CreateProduct request) {
        var product = catalog.create(request.sku(), new CatalogDetails(request.name(), request.description(),
                request.category(), request.price(), request.weightKg()), request.stock());
        return ResponseEntity.created(URI.create("/api/v1/products/" + product.id())).body(product);
    }

    @GetMapping(path = "/{id}", produces = APPLICATION_JSON_VALUE)
    ProductResponse get(@PathVariable String id) {
        return catalog.get(productId(id));
    }

    @PutMapping(path = "/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ProductResponse replace(@PathVariable String id, @Valid @RequestBody ReplaceProduct request) {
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
        return catalog.list(CatalogSearch.from(filters));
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

    private static CatalogException invalidId() {
        return CatalogException.invalid("id", "Must be a positive 64-bit integer");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CreateProduct(
            @NotBlank @Size(max = 255) String name,
            @NotBlank @Size(max = 100) String sku,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 100) String category,
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
            @NotNull @PositiveOrZero Integer stock,
            @NotNull @Positive @Digits(integer = 7, fraction = 3) BigDecimal weightKg) {
    }

    record ReplaceProduct(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 2000) String description,
            @NotBlank @Size(max = 100) String category,
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal price,
            @NotNull @Positive @Digits(integer = 7, fraction = 3) BigDecimal weightKg) {
    }
}
