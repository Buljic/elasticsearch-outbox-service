create table products (
    id uuid primary key,
    sku varchar(64) not null,
    name varchar(255) not null,
    description text,
    brand varchar(128) not null,
    category varchar(128) not null,
    price numeric(19, 2) not null,
    currency varchar(3) not null,
    status varchar(32) not null,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);

create unique index uk_products_sku on products (sku);
create index idx_products_brand on products (brand);
create index idx_products_category on products (category);
create index idx_products_status on products (status);
create index idx_products_updated_at on products (updated_at desc);

create table product_tags (
    product_id uuid not null,
    tag varchar(64) not null,
    primary key (product_id, tag),
    constraint fk_product_tags_product
        foreign key (product_id) references products (id) on delete cascade
);

create index idx_product_tags_tag on product_tags (tag);

create table outbox_event (
    id uuid primary key,
    aggregate_type varchar(64) not null,
    aggregate_id uuid not null,
    event_type varchar(64) not null,
    payload text not null,
    status varchar(32) not null,
    retry_count integer not null default 0,
    next_attempt_at timestamp with time zone not null,
    processed_at timestamp with time zone null,
    last_error text null,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null
);

create index idx_outbox_event_polling
    on outbox_event (status, next_attempt_at, created_at);

create index idx_outbox_event_aggregate
    on outbox_event (aggregate_type, aggregate_id);
