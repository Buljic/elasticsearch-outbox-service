package ba.unze.imad.productsearch.api;

import ba.unze.imad.productsearch.domain.ProductCommand;
import ba.unze.imad.productsearch.domain.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record UpsertProductRequest(
        @NotBlank @Size(max = 64) String sku,
        @NotBlank @Size(max = 255) String name,
        @Size(max = 4000) String description,
        @NotBlank @Size(max = 128) String brand,
        @NotBlank @Size(max = 128) String category,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal price,
        @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter uppercase ISO code") String currency,
        @NotNull ProductStatus status,
        List<@NotBlank @Size(max = 64) String> tags
) {

    public ProductCommand toCommand() {
        return new ProductCommand(
                sku,
                name,
                description,
                brand,
                category,
                price,
                currency,
                status,
                tags == null ? List.of() : tags
        );
    }
}
