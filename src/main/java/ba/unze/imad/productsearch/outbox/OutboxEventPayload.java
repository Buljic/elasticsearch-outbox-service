package ba.unze.imad.productsearch.outbox;

import java.util.UUID;

public record OutboxEventPayload(UUID productId) {
}
