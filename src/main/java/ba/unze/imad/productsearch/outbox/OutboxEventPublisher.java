package ba.unze.imad.productsearch.outbox;

import ba.unze.imad.productsearch.domain.OutboxEvent;
import ba.unze.imad.productsearch.domain.OutboxEventStatus;
import ba.unze.imad.productsearch.persistence.OutboxEventRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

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
        return objectMapper.writeValueAsString(payload);
    }
}
