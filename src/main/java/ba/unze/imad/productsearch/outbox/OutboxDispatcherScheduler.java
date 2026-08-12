package ba.unze.imad.productsearch.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.outbox.dispatcher", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxDispatcherScheduler {

    private final OutboxDispatcherService outboxDispatcherService;

    public OutboxDispatcherScheduler(OutboxDispatcherService outboxDispatcherService) {
        this.outboxDispatcherService = outboxDispatcherService;
    }

    @Scheduled(fixedDelayString = "${app.outbox.dispatcher.fixed-delay-ms:5000}")
    public void dispatchPendingEvents() {
        outboxDispatcherService.dispatchPendingEvents();
    }
}
