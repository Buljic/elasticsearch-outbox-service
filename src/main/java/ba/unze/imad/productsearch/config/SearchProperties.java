package ba.unze.imad.productsearch.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.search")
public record SearchProperties(
        @NotBlank String aliasName,
        @NotBlank String indexPrefix,
        @Min(1) int reindexBatchSize
) {
}
