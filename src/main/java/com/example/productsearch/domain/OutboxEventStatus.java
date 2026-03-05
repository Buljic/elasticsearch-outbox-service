package com.example.productsearch.domain;

public enum OutboxEventStatus {
    PENDING,
    RETRY,
    PROCESSED,
    FAILED
}
