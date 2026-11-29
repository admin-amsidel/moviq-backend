-- Brand logos: each brand may upload its logo (PNG or JPEG), printed on its invoices and labels. Kept in its own table so
-- lists of brands stay light; brand.logo_updated_at says a brand has one (and changes when it is replaced).
-- Only adds. Revert by hand: db/revert/V8__brand_logo__revert.sql

alter table brand add column logo_updated_at timestamptz;

create table brand_logo (
    id           uuid primary key,
    company_id   uuid          not null references company (id),
    brand_id     uuid          not null references brand (id) on delete cascade,
    file_name    varchar(200)  not null,
    content_type varchar(100)  not null,
    size_bytes   integer       not null,
    width_px     integer       not null,
    height_px    integer       not null,
    content      bytea         not null,
    created_at   timestamptz   not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint        not null default 0,
    constraint uq_brand_logo_brand unique (brand_id)
);
