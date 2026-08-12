package ba.unze.imad.productsearch.outbox;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.outbox.dispatcher")
public record OutboxDispatcherProperties(
        boolean enabled,
        @Min(1) int batchSize,
        @Min(1) long fixedDelayMs,
        @NotNull Duration baseBackoff,
        @NotNull Duration maxBackoff,
        @Min(1) int maxRetries
) {
}
