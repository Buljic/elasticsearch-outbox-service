package ba.unze.imad.productsearch.domain;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public record ProductCommand(
        String sku,
        String name,
        String description,
        String brand,
        String category,
        BigDecimal price,
        String currency,
        ProductStatus status,
        List<String> tags
) {

    public String normalizedSku() {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    public String normalizedName() {
        return name.trim();
    }

    public String normalizedDescription() {
        return description == null ? null : description.trim();
    }

    public String normalizedBrand() {
        return brand.trim().toLowerCase(Locale.ROOT);
    }

    public String normalizedCategory() {
        return category.trim().toLowerCase(Locale.ROOT);
    }

    public String normalizedCurrency() {
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    public Set<String> normalizedTags() {
        return tags == null
                ? Set.of()
                : tags.stream()
                .map(tag -> tag.trim().toLowerCase(Locale.ROOT))
                .filter(tag -> !tag.isBlank())
                .collect(LinkedHashSet::new, LinkedHashSet::add, LinkedHashSet::addAll);
    }
}
