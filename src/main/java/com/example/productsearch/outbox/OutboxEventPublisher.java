package com.example.productsearch.outbox;

import com.example.productsearch.domain.OutboxEvent;
import com.example.productsearch.domain.OutboxEventStatus;
import com.example.productsearch.persistence.OutboxEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OutboxEventPublisher {

    private static final String PRODUCT_AGGREGATE_TYPE = "PRODUCT";
    private static final String PRODUCT_UPSERTED_EVENT = "PRODUCT_UPSERTED";

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxEventPublisher(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    public void publishProductUpsert(UUID productId, Instant occurredAt) {
        outboxEventRepository.save(new OutboxEvent(
                UUID.randomUUID(),
                PRODUCT_AGGREGATE_TYPE,
                productId,
                PRODUCT_UPSERTED_EVENT,
                serialize(new OutboxEventPayload(productId)),
                OutboxEventStatus.PENDING,
                0,
                occurredAt,
                occurredAt,
                occurredAt
        ));
    }

    private String serialize(OutboxEventPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize outbox payload", exception);
        }
    }
}
