package ba.unze.imad.productsearch.outbox;

import ba.unze.imad.productsearch.domain.OutboxEvent;
import ba.unze.imad.productsearch.persistence.OutboxEventRepository;
import ba.unze.imad.productsearch.search.ProductIndexingService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxDispatcherService {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxDispatcherService.class);

    private final OutboxEventRepository outboxEventRepository;
    private final ProductIndexingService productIndexingService;
    private final OutboxDispatcherProperties properties;
    private final Clock clock;
    private final Counter dispatchedCounter;
    private final Counter failedCounter;
    private final Counter retriedCounter;
    private final DistributionSummary batchSizeSummary;

    public OutboxDispatcherService(
            OutboxEventRepository outboxEventRepository,
            ProductIndexingService productIndexingService,
            OutboxDispatcherProperties properties,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.productIndexingService = productIndexingService;
        this.properties = properties;
        this.clock = clock;
        this.dispatchedCounter = Counter.builder("outbox.events.dispatched")
                .description("Events successfully indexed into Elasticsearch")
                .register(meterRegistry);
        this.failedCounter = Counter.builder("outbox.events.failed")
                .description("Events permanently failed after max retries")
                .register(meterRegistry);
        this.retriedCounter = Counter.builder("outbox.events.retried")
                .description("Events scheduled for retry")
                .register(meterRegistry);
        this.batchSizeSummary = DistributionSummary.builder("outbox.dispatcher.batch.size")
                .description("Number of outbox events processed per dispatcher cycle")
                .register(meterRegistry);
    }

    @Transactional
    public int dispatchPendingEvents() {
        Instant now = Instant.now(clock);
        List<OutboxEvent> events = outboxEventRepository.lockNextPendingEvents(now, properties.batchSize());
        for (OutboxEvent event : events) {
            try {
                productIndexingService.upsertProduct(event.getAggregateId());
                event.markProcessed(now);
                dispatchedCounter.increment();
            } catch (Exception exception) {
                handleFailure(event, now, exception);
            }
        }
        batchSizeSummary.record(events.size());
        return events.size();
    }

    private void handleFailure(OutboxEvent event, Instant now, Exception exception) {
        int nextRetryCount = event.getRetryCount() + 1;
        if (nextRetryCount >= properties.maxRetries()) {
            event.markFailed(exception.getMessage(), now);
            failedCounter.increment();
            LOGGER.error("Outbox event {} permanently failed after {} retries", event.getId(), nextRetryCount, exception);
            return;
        }

        Instant nextAttemptAt = now.plus(calculateBackoff(nextRetryCount));
        event.markRetry(nextAttemptAt, exception.getMessage(), now);
        retriedCounter.increment();
        LOGGER.warn(
                "Outbox event {} failed, scheduling retry {} at {}",
                event.getId(),
                nextRetryCount,
                nextAttemptAt,
                exception
        );
    }

    private Duration calculateBackoff(int nextRetryCount) {
        long multiplier = 1L << Math.min(Math.max(nextRetryCount - 1, 0), 16);
        Duration delay = properties.baseBackoff().multipliedBy(multiplier);
        return delay.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : delay;
    }
}
