-- Shipment management (requirement 13): a shipment per confirmed booking, with its fleet, crew, current station and
-- status, and its station-by-station updates (never overwritten) and scanned items.
-- Revert by hand with db/revert/V5__shipments__revert.sql (outside the migration path, never run by Flyway).

create table shipment (
    id                 uuid primary key,
    company_id         uuid          not null references company (id),
    brand_id           uuid          not null references brand (id),
    shipment_number    varchar(40)   not null,
    booking_id         uuid          not null unique references booking (id),
    track_id           varchar(20)   not null,
    fleet_id           uuid references fleet (id),
    crew_id            uuid references crew (id),
    start_at           timestamptz,
    current_station_id uuid references station (id),
    status             varchar(30)   not null,
    last_update_at     timestamptz,
    delivered_at       timestamptz,
    remarks            varchar(1000),
    created_at         timestamptz   not null,
    created_by         varchar(120),
    updated_at         timestamptz,
    updated_by         varchar(120),
    version            bigint        not null default 0,
    unique (company_id, shipment_number)
);
create index ix_shipment_brand on shipment (company_id, brand_id, status);
create index ix_shipment_track on shipment (track_id);

-- station updates: one row each, kept as they were entered (created_by / created_at = updated by / update time)
alter table shipment_event add column shipment_id  uuid references shipment (id) on delete cascade;
alter table shipment_event add column arrival_at   timestamptz;
alter table shipment_event add column departure_at timestamptz;
-- statuses such as PROCESSING_AT_STATION are longer than 20
alter table shipment_event alter column event_type type varchar(30);
create index ix_shipment_event_shipment on shipment_event (shipment_id, occurred_at);
create index ix_shipment_event_station on shipment_event (station_id, occurred_at);

alter table shipment_item add column shipment_id uuid references shipment (id) on delete cascade;
create index ix_shipment_item_shipment on shipment_item (shipment_id, scanned_at);

do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
