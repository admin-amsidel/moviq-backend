-- REVERT of V6__finance.sql: removes invoice history, invoice documents, payment receipts, the columns V6 added, and
-- its Flyway row. NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V6 failed or must be
-- undone, with the API stopped (start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V6__finance__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Generated and uploaded invoice documents, receipts, invoice history and refund records are lost (refund rows are
-- deleted: they would count as payments without their kind).

begin;

drop table if exists payment_receipt cascade;
drop table if exists invoice_file cascade;
drop table if exists invoice_history cascade;

delete from payment where kind = 'REFUND';
drop index if exists ix_payment_refund;
drop index if exists ix_payment_invoice;
alter table payment drop column if exists gateway_detail;
alter table payment drop column if exists gateway_method;
alter table payment drop column if exists failure;
alter table payment drop column if exists received_by;
alter table payment drop column if exists refund_of;
alter table payment drop column if exists kind;

drop index if exists ix_invoice_customer;
alter table invoice drop column if exists cancelled_reason;
alter table invoice drop column if exists revision;
alter table invoice drop column if exists external_number;
alter table invoice drop column if exists source;
alter table invoice drop column if exists discount;
alter table invoice drop column if exists additional_label;
alter table invoice drop column if exists additional_charge;
alter table invoice drop column if exists labour_charge;
alter table invoice drop column if exists packing_charge;
alter table invoice drop column if exists transport_charge;
alter table invoice drop column if exists customer_tax_id;
alter table invoice drop column if exists customer_address;
alter table invoice drop column if exists supplier_address;
alter table invoice drop column if exists supplier_name;

alter table booking drop column if exists payment_count;
alter table booking drop column if exists invoice_count;
alter table booking drop column if exists invoiced_amount;
update booking set payment_status = 'PENDING' where payment_status = 'UNPAID';
update booking set payment_status = 'PARTIALLY_PAID' where payment_status = 'OVERPAID';
update booking set payment_status = 'PENDING' where payment_status = 'REFUNDED';
alter table booking alter column payment_status set default 'PENDING';
update booking set invoice_status = 'PENDING' where invoice_status in ('NOT_INVOICED', 'CANCELLED');
update booking set invoice_status = 'INVOICED' where invoice_status = 'FULLY_INVOICED';
alter table booking alter column invoice_status set default 'PENDING';

delete from flyway_schema_history where version = '6';

commit;
