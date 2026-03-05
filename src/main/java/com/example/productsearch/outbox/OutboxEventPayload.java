package com.example.productsearch.outbox;

import java.util.UUID;

public record OutboxEventPayload(UUID productId) {
}
