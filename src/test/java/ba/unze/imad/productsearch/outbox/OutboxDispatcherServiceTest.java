package ba.unze.imad.productsearch.outbox;

import ba.unze.imad.productsearch.domain.OutboxEvent;
import ba.unze.imad.productsearch.domain.OutboxEventStatus;
import ba.unze.imad.productsearch.persistence.OutboxEventRepository;
import ba.unze.imad.productsearch.search.ProductIndexingService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class OutboxDispatcherServiceTest {

    @Test
    void dispatcherSchedulesRetryWhenIndexingFails() {
        OutboxEventRepository outboxEventRepository = Mockito.mock(OutboxEventRepository.class);
        ProductIndexingService productIndexingService = Mockito.mock(ProductIndexingService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-03-21T10:15:30Z"), ZoneOffset.UTC);
        OutboxDispatcherProperties properties = new OutboxDispatcherProperties(
                true,
                10,
                5_000,
                java.time.Duration.ofSeconds(2),
                java.time.Duration.ofMinutes(2),
                5
        );

        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                "PRODUCT",
                UUID.randomUUID(),
                "PRODUCT_UPSERTED",
                "{\"productId\":\"123e4567-e89b-12d3-a456-426614174000\"}",
                OutboxEventStatus.PENDING,
                0,
                Instant.parse("2026-03-21T10:15:30Z"),
                Instant.parse("2026-03-21T10:15:30Z"),
                Instant.parse("2026-03-21T10:15:30Z")
        );

        when(outboxEventRepository.lockNextPendingEvents(any(), any(Integer.class))).thenReturn(List.of(event));
        doThrow(new IllegalStateException("elasticsearch unavailable")).when(productIndexingService).upsertProduct(any());

        OutboxDispatcherService service = new OutboxDispatcherService(
                outboxEventRepository,
                productIndexingService,
                properties,
                clock,
                new SimpleMeterRegistry()
        );

        int processed = service.dispatchPendingEvents();

        assertThat(processed).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.RETRY);
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isEqualTo(Instant.parse("2026-03-21T10:15:32Z"));
        assertThat(event.getLastError()).contains("elasticsearch unavailable");
    }
}
