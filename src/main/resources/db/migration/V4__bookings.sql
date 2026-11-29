-- Booking management (requirement 12): bookings of packages and bundles with a tracking ID, their lines, totals,
-- invoice and payment summary, and history.
-- Revert by hand with db/revert/V4__bookings__revert.sql (outside the migration path, never run by Flyway).

alter table booking add column supplier_phone   varchar(30);
alter table booking add column supplier_address varchar(300);
alter table booking add column package_count    integer        not null default 0;
alter table booking add column total_weight_kg  numeric(14, 3) not null default 0;
alter table booking add column total_volume_cbm numeric(14, 4) not null default 0;
-- PENDING, PARTIALLY_PAID, FULLY_PAID (from the payments against the booking)
alter table booking add column payment_status   varchar(20)    not null default 'PENDING';
alter table booking add column confirmed_at     timestamptz;
-- PENDING, PARTIALLY_INVOICED, INVOICED (from the booking's invoices)
alter table booking alter column invoice_status set default 'PENDING';
update booking set invoice_status = 'PENDING' where invoice_status = 'NOT_INVOICED';

-- what a booking carries: packages on their own and whole bundles, with the figures they had when booked
create table booking_line (
    id            uuid primary key,
    company_id    uuid           not null references company (id),
    brand_id      uuid           not null references brand (id),
    booking_id    uuid           not null references booking (id) on delete cascade,
    line_no       integer        not null,
    line_type     varchar(10)    not null,
    package_id    uuid references package (id),
    bundle_id     uuid references bundle (id),
    code          varchar(40)    not null,
    description   varchar(500),
    package_count integer        not null default 1,
    weight_kg     numeric(14, 3) not null default 0,
    volume_cbm    numeric(14, 4) not null default 0,
    charge        numeric(14, 2) not null default 0,
    currency      varchar(3)     not null,
    created_at    timestamptz    not null,
    created_by    varchar(120),
    updated_at    timestamptz,
    updated_by    varchar(120),
    version       bigint         not null default 0,
    unique (booking_id, line_no)
);
create index ix_booking_line_package on booking_line (package_id);
create index ix_booking_line_bundle on booking_line (bundle_id);

create table booking_history (
    id          uuid primary key,
    company_id  uuid           not null references company (id),
    brand_id    uuid           not null references brand (id),
    booking_id  uuid           not null references booking (id) on delete cascade,
    action      varchar(30)    not null,
    summary     varchar(1000),
    status      varchar(20),
    total_cost  numeric(14, 2),
    username    varchar(120),
    occurred_at timestamptz    not null,
    created_at  timestamptz    not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint         not null default 0
);
create index ix_booking_history on booking_history (booking_id, occurred_at);

do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
