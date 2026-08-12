package ba.unze.imad.productsearch.domain;

public enum OutboxEventStatus {
    PENDING,
    RETRY,
    PROCESSED,
    FAILED
}
