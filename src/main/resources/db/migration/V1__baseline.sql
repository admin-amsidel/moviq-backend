-- Moviq Portal baseline (rebuilt from scratch, 2026-11-12).
-- Every business table carries company_id (tenant, Hibernate @TenantId) and, where a brand owns the record, brand_id
-- (Hibernate brand filter): people of a brand see only that brand's records; owners see every brand.
-- Revert (manual only): moviq-backend/db/revert/V1__baseline__revert.sql

-- =====================================================================================================================
-- Company, brands, people and access
-- =====================================================================================================================

create table company (
    id          uuid primary key,
    code        varchar(20)  not null unique,
    name        varchar(150) not null,
    legal_name  varchar(200),
    email       varchar(150),
    phone       varchar(30),
    address     varchar(300),
    city        varchar(80),
    country     varchar(80),
    tax_id      varchar(40),
    currency    varchar(3)   not null default 'INR',
    timezone    varchar(40)  not null default 'Asia/Kolkata',
    active      boolean      not null default true,
    created_at  timestamptz  not null,
    updated_at  timestamptz,
    version     bigint       not null default 0
);

create table brand (
    id                  uuid primary key,
    company_id          uuid         not null references company (id),
    code                varchar(10)  not null,
    name                varchar(150) not null,
    active              boolean      not null default true,
    category            varchar(60),
    tagline             varchar(200),
    about               varchar(1000),
    address             varchar(500),
    gst_number          varchar(15),
    contact_number      varchar(20),
    email               varchar(150),
    website             varchar(150),
    currency            varchar(3)   not null default 'INR',
    color_palette       varchar(20),
    time_zone           varchar(50),
    owners              varchar(500),
    launched_date       date,
    bank_name           varchar(100),
    account_name        varchar(150),
    account_number      varchar(30),
    ifsc                varchar(11),
    upi_id              varchar(80),
    razorpay_key_id     varchar(40),
    razorpay_key_secret varchar(100),
    created_at          timestamptz  not null,
    created_by          varchar(120),
    updated_at          timestamptz,
    updated_by          varchar(120),
    version             bigint       not null default 0,
    unique (company_id, code)
);

create table app_user (
    id                   uuid primary key,
    company_id           uuid         not null references company (id),
    username             varchar(60)  not null unique,
    full_name            varchar(120) not null,
    email                varchar(150),
    phone                varchar(30),
    password_hash        varchar(100) not null,
    role                 varchar(20)  not null,
    brand_id             uuid references brand (id),
    partner_id           uuid,
    crew_id              uuid,
    active               boolean      not null default true,
    locked               boolean      not null default false,
    failed_attempts      integer      not null default 0,
    must_change_password boolean      not null default false,
    last_login_at        timestamptz,
    created_at           timestamptz  not null,
    updated_at           timestamptz,
    version              bigint       not null default 0
);
create index ix_app_user_company on app_user (company_id);
create index ix_app_user_brand on app_user (company_id, brand_id);

create table refresh_token (
    id         uuid primary key,
    user_id    uuid         not null references app_user (id) on delete cascade,
    token_hash varchar(64)  not null unique,
    expires_at timestamptz  not null,
    revoked    boolean      not null default false,
    created_at timestamptz  not null
);
create index ix_refresh_token_user on refresh_token (user_id);

create table audit_log (
    id          uuid primary key,
    company_id  uuid references company (id),
    action      varchar(60)  not null,
    entity_type varchar(60),
    entity_id   uuid,
    details     varchar(1000),
    username    varchar(120),
    occurred_at timestamptz  not null
);
create index ix_audit_company_time on audit_log (company_id, occurred_at desc);

create table number_sequence (
    company_id uuid        not null references company (id),
    seq_key    varchar(30) not null,
    period     integer     not null,
    next_value bigint      not null,
    primary key (company_id, seq_key, period)
);

create table notification (
    id         uuid primary key,
    company_id uuid          not null references company (id),
    user_id    uuid          not null references app_user (id) on delete cascade,
    title      varchar(200)  not null,
    message    varchar(1000) not null,
    link       varchar(300),
    type       varchar(20)   not null,
    is_read    boolean       not null default false,
    read_at    timestamptz,
    created_at timestamptz   not null,
    created_by varchar(120),
    updated_at timestamptz,
    updated_by varchar(120),
    version    bigint        not null default 0
);
create index ix_notification_user on notification (user_id, is_read, created_at desc);

create table menu_item (
    code        varchar(40)  primary key,
    name        varchar(80)  not null,
    description varchar(300),
    checkpoint  integer      not null unique,
    parent_code varchar(40),
    path        varchar(120),
    icon        varchar(40),
    own_tick    boolean      not null default false,
    sort_order  integer      not null default 0
);

create table menu_access (
    id           uuid primary key,
    company_id   uuid        not null references company (id),
    subject_type varchar(20) not null,
    subject_key  varchar(40) not null,
    checkpoint   varchar(10) not null,
    created_at   timestamptz not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint      not null default 0,
    unique (company_id, subject_type, subject_key, checkpoint)
);

-- the owner's lists: kinds of fleet unit (AIR / SEA / LAND, speed) and kinds of cargo (hazard flags)
create table config_item (
    id              uuid primary key,
    company_id      uuid         not null references company (id),
    brand_id        uuid references brand (id),
    list_type       varchar(20)  not null,
    code            varchar(30)  not null,
    name            varchar(80)  not null,
    group_name      varchar(40),
    transport_class varchar(10),
    flags           varchar(200),
    avg_speed_kmh   integer,
    icon            varchar(40),
    sort_order      integer      not null default 0,
    active          boolean      not null default true,
    created_at      timestamptz  not null,
    created_by      varchar(120),
    updated_at      timestamptz,
    updated_by      varchar(120),
    version         bigint       not null default 0,
    unique (company_id, list_type, code)
);

-- =====================================================================================================================
-- Customers and partners (customer, agent, carrier, vendor) with bank details
-- =====================================================================================================================

create table partner (
    id                 uuid primary key,
    company_id         uuid           not null references company (id),
    brand_id           uuid           not null references brand (id),
    code               varchar(40)    not null,
    type               varchar(20)    not null,
    name               varchar(150)   not null,
    category           varchar(20)    not null default 'CORPORATE',
    contact_name       varchar(120),
    email              varchar(150),
    phone              varchar(30),
    tax_id             varchar(40),
    id_number          varchar(40),
    address            varchar(300),
    city               varchar(80),
    country            varchar(80),
    credit_limit       numeric(14, 2),
    payment_terms_days integer,
    commission_rate    numeric(5, 2),
    territory          varchar(120),
    bank_name          varchar(100),
    account_name       varchar(150),
    account_number     varchar(30),
    ifsc               varchar(11),
    upi_id             varchar(80),
    notes              varchar(1000),
    active             boolean        not null default true,
    created_at         timestamptz    not null,
    created_by         varchar(120),
    updated_at         timestamptz,
    updated_by         varchar(120),
    version            bigint         not null default 0,
    unique (company_id, code)
);
create index ix_partner_brand on partner (company_id, brand_id, type);

-- =====================================================================================================================
-- Transfer: stations, fleet (every kind of transport) and crew
-- =====================================================================================================================

create table station (
    id           uuid primary key,
    company_id   uuid             not null references company (id),
    brand_id     uuid             not null references brand (id),
    code         varchar(20)      not null,
    name         varchar(120)     not null,
    station_type varchar(20)      not null,
    address      varchar(300),
    city         varchar(80),
    country      varchar(80),
    latitude     double precision,
    longitude    double precision,
    active       boolean          not null default true,
    created_at   timestamptz      not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint           not null default 0,
    unique (company_id, brand_id, code)
);

create table fleet (
    id                    uuid primary key,
    company_id            uuid             not null references company (id),
    brand_id              uuid             not null references brand (id),
    code                  varchar(30)      not null,
    unit_kind             varchar(30)      not null,
    transport_class       varchar(10)      not null,
    name                  varchar(120),
    registration_no       varchar(40),
    tracking_id           varchar(60),
    device_token_hash     varchar(64),
    capacity_weight       numeric(14, 2),
    weight_unit           varchar(5)       not null default 'KG',
    capacity_kg           numeric(14, 2),
    capacity_cbm          numeric(12, 2),
    status                varchar(20)      not null default 'AVAILABLE',
    active                boolean          not null default true,
    insurance_no          varchar(60),
    insurance_valid_until date,
    registration_date     date,
    permit_no             varchar(60),
    contact_phone         varchar(30),
    remarks               varchar(1000),
    last_latitude         double precision,
    last_longitude        double precision,
    last_speed            double precision,
    last_heading          double precision,
    last_seen_at          timestamptz,
    created_at            timestamptz      not null,
    created_by            varchar(120),
    updated_at            timestamptz,
    updated_by            varchar(120),
    version               bigint           not null default 0,
    unique (company_id, code)
);
create unique index ux_fleet_tracking on fleet (tracking_id) where tracking_id is not null;
create index ix_fleet_brand on fleet (company_id, brand_id);

create table crew (
    id                uuid primary key,
    company_id        uuid          not null references company (id),
    brand_id          uuid          not null references brand (id),
    code              varchar(30)   not null,
    full_name         varchar(120)  not null,
    phone             varchar(30),
    email             varchar(120),
    date_of_birth     date,
    crew_role         varchar(20)   not null,
    license_no        varchar(60),
    license_from      date,
    license_expiry    date,
    health_status     varchar(20)   not null default 'FIT',
    last_checkup_date date,
    fleet_kind        varchar(30),
    fleet_id          uuid references fleet (id),
    experience_years  numeric(4, 1),
    joined_date       date,
    status            varchar(20)   not null default 'AVAILABLE',
    active            boolean       not null default true,
    user_id           uuid references app_user (id),
    remarks           varchar(1000),
    created_at        timestamptz   not null,
    created_by        varchar(120),
    updated_at        timestamptz,
    updated_by        varchar(120),
    version           bigint        not null default 0,
    unique (company_id, code)
);
create index ix_crew_brand on crew (company_id, brand_id);

create table gps_location (
    id          uuid primary key,
    company_id  uuid             not null references company (id),
    fleet_id    uuid             not null references fleet (id),
    device_id   varchar(60),
    latitude    double precision not null,
    longitude   double precision not null,
    speed       double precision,
    heading     double precision,
    accuracy    double precision,
    altitude    double precision,
    recorded_at timestamptz      not null,
    received_at timestamptz      not null,
    source      varchar(20)      not null,
    created_at  timestamptz      not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint           not null default 0,
    unique (fleet_id, recorded_at)
);

-- =====================================================================================================================
-- Warehouse: warehouses, products, inventory
-- =====================================================================================================================

create table warehouse (
    id            uuid primary key,
    company_id    uuid           not null references company (id),
    brand_id      uuid           not null references brand (id),
    code          varchar(20)    not null,
    name          varchar(120)   not null,
    warehouse_type varchar(20)   not null,
    address       varchar(300),
    city          varchar(80),
    country       varchar(80),
    station_id    uuid references station (id),
    capacity_m2   numeric(12, 2),
    manager_name  varchar(120),
    phone         varchar(30),
    active        boolean        not null default true,
    created_at    timestamptz    not null,
    created_by    varchar(120),
    updated_at    timestamptz,
    updated_by    varchar(120),
    version       bigint         not null default 0,
    unique (company_id, brand_id, code)
);

create table product (
    id            uuid primary key,
    company_id    uuid           not null references company (id),
    brand_id      uuid           not null references brand (id),
    code          varchar(40)    not null,
    name          varchar(150)   not null,
    manufacturer  varchar(150),
    cargo_kind    varchar(30),
    description   varchar(1000),
    active        boolean        not null default true,
    created_at    timestamptz    not null,
    created_by    varchar(120),
    updated_at    timestamptz,
    updated_by    varchar(120),
    version       bigint         not null default 0,
    unique (company_id, brand_id, code)
);

create table inventory_item (
    id                uuid primary key,
    company_id        uuid           not null references company (id),
    brand_id          uuid           not null references brand (id),
    warehouse_id      uuid           not null references warehouse (id),
    product_id        uuid           not null references product (id),
    sku               varchar(60)    not null,
    uom               varchar(10)    not null,
    quantity          numeric(14, 3) not null default 0 check (quantity >= 0),
    weight_kg         numeric(12, 3),
    volume_cbm        numeric(12, 4),
    unit_price        numeric(14, 2),
    currency          varchar(3)     not null default 'INR',
    reorder_level     numeric(14, 3),
    last_restocked_at timestamptz,
    active            boolean        not null default true,
    created_at        timestamptz    not null,
    created_by        varchar(120),
    updated_at        timestamptz,
    updated_by        varchar(120),
    version           bigint         not null default 0,
    unique (company_id, warehouse_id, sku)
);
create index ix_inventory_brand on inventory_item (company_id, brand_id);

create table inventory_movement (
    id           uuid primary key,
    company_id   uuid           not null references company (id),
    brand_id     uuid           not null references brand (id),
    inventory_id uuid           not null references inventory_item (id) on delete cascade,
    movement_type varchar(20)   not null,
    quantity     numeric(14, 3) not null,
    balance      numeric(14, 3) not null,
    reference    varchar(60),
    note         varchar(300),
    occurred_at  timestamptz    not null,
    created_at   timestamptz    not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint         not null default 0
);
create index ix_movement_item on inventory_movement (inventory_id, occurred_at desc);

-- =====================================================================================================================
-- Pricing: rate rules per brand, transfer mode, kind of unit and courier dates
-- =====================================================================================================================

create table pricing_rule (
    id               uuid primary key,
    company_id       uuid           not null references company (id),
    brand_id         uuid           not null references brand (id),
    name             varchar(120)   not null,
    transfer_mode    varchar(20),
    unit_kind        varchar(30),
    valid_from       date,
    valid_to         date,
    per_kg           numeric(12, 2) not null default 0,
    per_cbm          numeric(12, 2) not null default 0,
    packing_charge   numeric(12, 2) not null default 0,
    labour_charge    numeric(12, 2) not null default 0,
    transport_charge numeric(12, 2) not null default 0,
    min_charge       numeric(12, 2) not null default 0,
    currency         varchar(3)     not null default 'INR',
    active           boolean        not null default true,
    notes            varchar(500),
    created_at       timestamptz    not null,
    created_by       varchar(120),
    updated_at       timestamptz,
    updated_by       varchar(120),
    version          bigint         not null default 0
);
create index ix_pricing_brand on pricing_rule (company_id, brand_id, active);

-- =====================================================================================================================
-- Packaging: packages (one QR each) and bundles of packages
-- =====================================================================================================================

create table bundle (
    id                  uuid primary key,
    company_id          uuid           not null references company (id),
    brand_id            uuid           not null references brand (id),
    bundle_code         varchar(40)    not null,
    transfer_mode       varchar(20),
    package_count       integer        not null default 0,
    total_weight_kg     numeric(14, 3) not null default 0,
    expected_volume_cbm numeric(14, 4) not null default 0,
    status              varchar(20)    not null,
    booking_id          uuid,
    notes               varchar(500),
    created_at          timestamptz    not null,
    created_by          varchar(120),
    updated_at          timestamptz,
    updated_by          varchar(120),
    version             bigint         not null default 0,
    unique (company_id, bundle_code)
);

create table package (
    id                     uuid primary key,
    company_id             uuid           not null references company (id),
    brand_id               uuid           not null references brand (id),
    package_code           varchar(40)    not null,
    status                 varchar(20)    not null,
    product_id             uuid references product (id),
    product_code           varchar(40),
    inventory_id           uuid references inventory_item (id),
    quantity               numeric(14, 3) not null default 1,
    supplier_id            uuid references partner (id),
    customer_id            uuid references partner (id),
    consignor_name         varchar(150),
    consignor_address      varchar(300),
    consignor_id_no        varchar(40),
    consignee_name         varchar(150),
    consignee_phone        varchar(30),
    consignee_address      varchar(300),
    product_owner          varchar(150),
    origin                 varchar(150),
    destination            varchar(150),
    transfer_modes         varchar(100),
    priority               varchar(20)    not null default 'NORMAL',
    start_station_id       uuid references station (id),
    destination_station_id uuid references station (id),
    pickup_at              timestamptz,
    expected_delivery_at   timestamptz,
    charge_method          varchar(10)    not null default 'MANUAL',
    pricing_rule_id        uuid references pricing_rule (id),
    description            varchar(500),
    weight_kg              numeric(14, 3),
    volume_cbm             numeric(14, 4),
    packing_charge         numeric(12, 2) not null default 0,
    labour_charge          numeric(12, 2) not null default 0,
    transport_charge       numeric(12, 2) not null default 0,
    total_charge           numeric(14, 2) not null default 0,
    currency               varchar(3)     not null default 'INR',
    bundle_id              uuid references bundle (id),
    booking_id             uuid,
    notes                  varchar(500),
    created_at             timestamptz    not null,
    created_by             varchar(120),
    updated_at             timestamptz,
    updated_by             varchar(120),
    version                bigint         not null default 0,
    unique (company_id, package_code)
);
create index ix_package_brand on package (company_id, brand_id, status);
create index ix_package_bundle on package (bundle_id);

-- =====================================================================================================================
-- Bookings (one track id each), shipment tracking at station points, scanned items
-- =====================================================================================================================

create table booking (
    id                   uuid primary key,
    company_id           uuid           not null references company (id),
    brand_id             uuid           not null references brand (id),
    booking_number       varchar(40)    not null,
    track_id             varchar(20)    not null unique,
    customer_id          uuid           not null references partner (id),
    customer_name        varchar(150)   not null,
    package_id           uuid references package (id),
    bundle_id            uuid references bundle (id),
    supplier_id          uuid references partner (id),
    supplier_name        varchar(150),
    receiver_name        varchar(150),
    receiver_phone       varchar(30),
    receiver_address     varchar(300),
    from_station_id      uuid references station (id),
    to_station_id        uuid references station (id),
    booking_date         date           not null,
    start_at             timestamptz,
    expected_delivery_at timestamptz,
    delivered_at         timestamptz,
    total_cost           numeric(14, 2) not null default 0,
    currency             varchar(3)     not null default 'INR',
    status               varchar(20)    not null,
    invoice_status       varchar(20)    not null default 'NOT_INVOICED',
    invoice_ids          varchar(1000),
    paid_amount          numeric(14, 2) not null default 0,
    payment_type         varchar(20),
    current_fleet_id     uuid references fleet (id),
    current_crew_id      uuid references crew (id),
    current_station_id   uuid references station (id),
    remarks              varchar(1000),
    created_at           timestamptz    not null,
    created_by           varchar(120),
    updated_at           timestamptz,
    updated_by           varchar(120),
    version              bigint         not null default 0,
    unique (company_id, booking_number)
);
create index ix_booking_brand on booking (company_id, brand_id, status);
create index ix_booking_customer on booking (company_id, customer_id);
alter table package add constraint fk_package_booking foreign key (booking_id) references booking (id);
alter table bundle add constraint fk_bundle_booking foreign key (booking_id) references booking (id);

create table shipment_event (
    id           uuid primary key,
    company_id   uuid             not null references company (id),
    brand_id     uuid             not null references brand (id),
    booking_id   uuid             not null references booking (id) on delete cascade,
    track_id     varchar(20)      not null,
    event_type   varchar(20)      not null,
    fleet_id     uuid references fleet (id),
    crew_id      uuid references crew (id),
    station_id   uuid references station (id),
    occurred_at  timestamptz      not null,
    remarks      varchar(1000),
    scanned_code varchar(60),
    source       varchar(10)      not null default 'MANUAL',
    latitude     double precision,
    longitude    double precision,
    created_at   timestamptz      not null,
    created_by   varchar(120),
    updated_at   timestamptz,
    updated_by   varchar(120),
    version      bigint           not null default 0
);
create index ix_shipment_event_booking on shipment_event (booking_id, occurred_at);
create index ix_shipment_event_track on shipment_event (company_id, track_id);

create table shipment_item (
    id          uuid primary key,
    company_id  uuid         not null references company (id),
    brand_id    uuid         not null references brand (id),
    booking_id  uuid         not null references booking (id) on delete cascade,
    event_id    uuid references shipment_event (id) on delete set null,
    item_type   varchar(20)  not null,
    item_code   varchar(60)  not null,
    description varchar(300),
    station_id  uuid references station (id),
    scanned_at  timestamptz  not null,
    created_at  timestamptz  not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint       not null default 0
);
create index ix_shipment_item_booking on shipment_item (booking_id, scanned_at);

-- =====================================================================================================================
-- Finance: invoices per booking and the payment history of each booking
-- =====================================================================================================================

create table invoice (
    id             uuid primary key,
    company_id     uuid           not null references company (id),
    brand_id       uuid           not null references brand (id),
    invoice_number varchar(40)    not null,
    booking_id     uuid           not null references booking (id),
    customer_id    uuid           not null references partner (id),
    customer_name  varchar(150)   not null,
    invoice_date   date           not null,
    due_date       date           not null,
    status         varchar(20)    not null,
    currency       varchar(3)     not null,
    subtotal       numeric(14, 2) not null default 0,
    tax_rate       numeric(5, 2)  not null default 0,
    tax_amount     numeric(14, 2) not null default 0,
    total          numeric(14, 2) not null default 0,
    amount_paid    numeric(14, 2) not null default 0,
    notes          varchar(1000),
    created_at     timestamptz    not null,
    created_by     varchar(120),
    updated_at     timestamptz,
    updated_by     varchar(120),
    version        bigint         not null default 0,
    unique (company_id, invoice_number)
);
create index ix_invoice_booking on invoice (booking_id);

create table invoice_item (
    id          uuid primary key,
    company_id  uuid           not null references company (id),
    invoice_id  uuid           not null references invoice (id) on delete cascade,
    line_no     integer        not null,
    charge_code varchar(20)    not null,
    description varchar(300)   not null,
    quantity    numeric(12, 3) not null default 1,
    unit_price  numeric(14, 2) not null default 0,
    amount      numeric(14, 2) not null default 0,
    created_at  timestamptz    not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint         not null default 0
);

create table payment (
    id                  uuid primary key,
    company_id          uuid           not null references company (id),
    brand_id            uuid           not null references brand (id),
    payment_number      varchar(40)    not null,
    booking_id          uuid           not null references booking (id),
    invoice_id          uuid references invoice (id),
    customer_id         uuid           not null references partner (id),
    amount              numeric(14, 2) not null,
    currency            varchar(3)     not null,
    method              varchar(20)    not null,
    status              varchar(20)    not null,
    reference           varchar(100),
    paid_at             timestamptz,
    notes               varchar(500),
    razorpay_order_id   varchar(60),
    razorpay_payment_id varchar(60),
    created_at          timestamptz    not null,
    created_by          varchar(120),
    updated_at          timestamptz,
    updated_by          varchar(120),
    version             bigint         not null default 0,
    unique (company_id, payment_number)
);
create index ix_payment_booking on payment (booking_id, paid_at);
create unique index ux_payment_razorpay_order on payment (razorpay_order_id) where razorpay_order_id is not null;

-- Supabase exposes schemas to its public REST API only when configured; make the intent explicit: the browser roles get
-- nothing here, only the API (connecting as the database owner) reads these tables.
do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on schema ${flyway:defaultSchema} from anon';
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on schema ${flyway:defaultSchema} from authenticated';
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
