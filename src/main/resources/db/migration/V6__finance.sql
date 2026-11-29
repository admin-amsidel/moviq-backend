-- Finance (requirements 15 and 16): invoices per booking with their charges, generated PDFs and uploaded documents,
-- invoice history; payments (partial, per invoice, online through Razorpay) with receipts and refunds kept as their own
-- records; the booking's invoice and payment status values of the requirement.
-- Revert by hand with db/revert/V6__finance__revert.sql (outside the migration path, never run by Flyway).

-- ---------------------------------------------------------------- invoices
alter table invoice add column supplier_name     varchar(150);
alter table invoice add column supplier_address  varchar(300);
alter table invoice add column customer_address  varchar(400);
alter table invoice add column customer_tax_id   varchar(40);
alter table invoice add column transport_charge  numeric(14, 2) not null default 0;
alter table invoice add column packing_charge    numeric(14, 2) not null default 0;
alter table invoice add column labour_charge     numeric(14, 2) not null default 0;
alter table invoice add column additional_charge numeric(14, 2) not null default 0;
alter table invoice add column additional_label  varchar(150);
alter table invoice add column discount          numeric(14, 2) not null default 0;
-- GENERATED here, or UPLOADED (an invoice made elsewhere: its own number and document)
alter table invoice add column source            varchar(10)    not null default 'GENERATED';
alter table invoice add column external_number   varchar(60);
alter table invoice add column revision          integer        not null default 1;
alter table invoice add column cancelled_reason  varchar(500);
create index ix_invoice_customer on invoice (company_id, customer_id);

-- every change of an invoice
create table invoice_history (
    id          uuid primary key,
    company_id  uuid           not null references company (id),
    brand_id    uuid           not null references brand (id),
    invoice_id  uuid           not null references invoice (id) on delete cascade,
    action      varchar(30)    not null,
    summary     varchar(1000),
    total       numeric(14, 2),
    status      varchar(20),
    username    varchar(120),
    occurred_at timestamptz    not null,
    created_at  timestamptz    not null,
    created_by  varchar(120),
    updated_at  timestamptz,
    updated_by  varchar(120),
    version     bigint         not null default 0
);
create index ix_invoice_history on invoice_history (invoice_id, occurred_at);

-- invoice documents: each generated PDF (one per revision, kept) and uploaded files
create table invoice_file (
    id           uuid primary key,
    company_id   uuid          not null references company (id),
    brand_id     uuid          not null references brand (id),
    invoice_id   uuid          not null references invoice (id) on delete cascade,
    kind         varchar(10)   not null,
    revision     integer,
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
create index ix_invoice_file on invoice_file (invoice_id, created_at);

-- ---------------------------------------------------------------- payments
-- PAYMENT or REFUND (a refund is its own record pointing at the payment; the payment itself never changes)
alter table payment add column kind          varchar(10)  not null default 'PAYMENT';
alter table payment add column refund_of     uuid references payment (id);
alter table payment add column received_by   varchar(120);
alter table payment add column failure       varchar(500);
-- where online money came from, as Razorpay reports it (for refunds): card network and last 4, or the UPI ID
alter table payment add column gateway_method varchar(20);
alter table payment add column gateway_detail varchar(150);
create index ix_payment_invoice on payment (invoice_id);
create index ix_payment_refund on payment (refund_of);

create table payment_receipt (
    id           uuid primary key,
    company_id   uuid          not null references company (id),
    brand_id     uuid          not null references brand (id),
    payment_id   uuid          not null references payment (id) on delete cascade,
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
create index ix_payment_receipt on payment_receipt (payment_id);

-- ---------------------------------------------------------------- the booking's statuses (requirement wording)
alter table booking alter column invoice_status set default 'NOT_INVOICED';
update booking set invoice_status = 'NOT_INVOICED' where invoice_status = 'PENDING';
update booking set invoice_status = 'FULLY_INVOICED' where invoice_status = 'INVOICED';
alter table booking alter column payment_status set default 'UNPAID';
update booking set payment_status = 'UNPAID' where payment_status = 'PENDING';
-- the booking's money in figures (kept up to date from its invoices and payments)
alter table booking add column invoiced_amount numeric(14, 2) not null default 0;
alter table booking add column invoice_count   integer        not null default 0;
alter table booking add column payment_count   integer        not null default 0;

do $$
begin
    if exists (select 1 from pg_roles where rolname = 'anon') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from anon';
    end if;
    if exists (select 1 from pg_roles where rolname = 'authenticated') then
        execute 'revoke all on all tables in schema ${flyway:defaultSchema} from authenticated';
    end if;
end $$;
