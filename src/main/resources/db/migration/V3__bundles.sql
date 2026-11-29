-- Bundle management (requirement 11): bundles of packages with their own QR code, their contents (a package in one
-- active bundle, or several when explicitly permitted) and their history.
-- Revert by hand with db/revert/V3__bundles__revert.sql (outside the migration path, never run by Flyway).

alter table bundle add column description      varchar(500);
alter table bundle add column customer_id      uuid references partner (id);
alter table bundle add column supplier_id      uuid references partner (id);
alter table bundle add column unit_kind        varchar(30);
-- the sum of the packages' volumes; expected_volume_cbm (V1) is what the person expects, e.g. with dunnage
alter table bundle add column total_volume_cbm numeric(14, 4) not null default 0;
create index ix_bundle_brand on bundle (company_id, brand_id, status);

-- the packages in a bundle; package.bundle_id keeps the bundle it was last added to
create table bundle_package (
    id          uuid primary key,
    company_id  uuid         not null references company (id),
    brand_id    uuid         not null references brand (id),
    bundle_id   uuid         not null references bundle (id) on delete cascade,
    package_id  uuid         not null references package (id),
    -- added although the package was in another active bundle (needs the "share packages" permission)
    shared      boolean      not null default false,
    created_at  timestamptz  not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint       not null default 0,
    unique (bundle_id, package_id)
);
create index ix_bundle_package_package on bundle_package (package_id);

-- every change of a bundle: created, packages added and removed, details changed, closed, reopened, cancelled
create table bundle_history (
    id              uuid primary key,
    company_id      uuid           not null references company (id),
    brand_id        uuid           not null references brand (id),
    bundle_id       uuid           not null references bundle (id) on delete cascade,
    action          varchar(30)    not null,
    summary         varchar(1000),
    package_count   integer,
    total_weight_kg numeric(14, 3),
    username        varchar(120),
    occurred_at     timestamptz    not null,
    created_at      timestamptz    not null,
    created_by      varchar(120),
    updated_at      timestamptz,
    updated_by      varchar(120),
    version         bigint         not null default 0
);
create index ix_bundle_history on bundle_history (bundle_id, occurred_at);

do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
