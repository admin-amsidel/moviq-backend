-- Packaging management (requirement 10): the courier / service provider on rate cards and packages, the weight and
-- volume parts of a package charge, multi-stage routes (legs) and the package and pricing history.
-- Revert by hand with db/revert/V2__packaging__revert.sql (outside the migration path, never run by Flyway).

-- a rate card may be for one courier / service provider (a CARRIER partner); empty = any provider
alter table pricing_rule add column carrier_id uuid references partner (id);

alter table package add column unit_kind         varchar(30);
alter table package add column carrier_id        uuid references partner (id);
-- the type of transfer the charge was worked out for (a package may travel by several)
alter table package add column pricing_mode      varchar(20);
alter table package add column pricing_rule_name varchar(120);
alter table package add column weight_charge     numeric(12, 2) not null default 0;
alter table package add column volume_charge     numeric(12, 2) not null default 0;
alter table package add column min_charge_applied boolean       not null default false;
create index ix_package_customer on package (customer_id);

-- the stages of a package's route: station to station, each with its own type of transfer and schedule
create table package_leg (
    id                uuid primary key,
    company_id        uuid         not null references company (id),
    brand_id          uuid         not null references brand (id),
    package_id        uuid         not null references package (id) on delete cascade,
    seq               integer      not null,
    from_station_id   uuid references station (id),
    to_station_id     uuid references station (id),
    transfer_mode     varchar(20)  not null,
    unit_kind         varchar(30),
    carrier_id        uuid references partner (id),
    planned_departure timestamptz,
    planned_arrival   timestamptz,
    notes             varchar(300),
    created_at        timestamptz  not null,
    created_by        varchar(120),
    updated_at        timestamptz,
    updated_by        varchar(120),
    version           bigint       not null default 0,
    unique (package_id, seq)
);

-- every change of a package: what changed and the charge it had afterwards
create table package_history (
    id            uuid primary key,
    company_id    uuid           not null references company (id),
    brand_id      uuid           not null references brand (id),
    package_id    uuid           not null references package (id) on delete cascade,
    action        varchar(30)    not null,
    summary       varchar(1000),
    charge_method varchar(10),
    pricing_rule_name varchar(120),
    total_charge  numeric(14, 2),
    currency      varchar(3),
    username      varchar(120),
    occurred_at   timestamptz    not null,
    created_at        timestamptz  not null,
    created_by        varchar(120),
    updated_at        timestamptz,
    updated_by        varchar(120),
    version           bigint       not null default 0
);
create index ix_package_history on package_history (package_id, occurred_at);

do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
