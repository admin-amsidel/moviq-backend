-- Shipment tracking (requirement 17): who received a delivered shipment, and proof of delivery (a photo or signed
-- note) attached to the station update that delivered it. Only adds: no existing row or column changes.
-- Revert by hand: db/revert/V7__tracking__revert.sql

alter table shipment_event add column received_by varchar(150);

create table shipment_proof (
    id           uuid primary key,
    company_id   uuid          not null references company (id),
    brand_id     uuid          not null references brand (id),
    shipment_id  uuid          not null references shipment (id) on delete cascade,
    event_id     uuid          not null references shipment_event (id) on delete cascade,
    file_name    varchar(200)  not null,
    content_type varchar(100)  not null,
    size_bytes   integer       not null,
    content      bytea         not null,
    created_at   timestamptz   not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint        not null default 0
);
create index ix_shipment_proof_shipment on shipment_proof (shipment_id, created_at);
