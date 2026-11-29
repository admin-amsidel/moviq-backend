-- Copyright (c) 2026 IANEL Technologies. All rights reserved.
--
-- ONE-OFF DATA CLEANUP (not a migration; never run by Flyway). Keeps every set-up record and only two sample
-- consignments, end to end:
--   BKG-MAIN-2026-000039  delivered: full station-by-station journey, invoiced
--   BKG-MAIN-2026-000038  in transit after a failed delivery attempt, partly invoiced
-- with their packages, shipments, station updates, proofs and invoices. Every other booking, package, bundle,
-- shipment, invoice and payment is deleted, with the audit entries of deleted records and signed-out / expired
-- sign-in tokens.
--
-- Kept untouched: company, brands and logos, users, menus and menu access, customers/partners, stations, fleet,
-- crew, warehouses, products, inventory, rate cards, kinds (config), number sequences (numbers carry on, so no
-- number is ever reused), notifications, login audit entries, live sign-ins.
--
-- Backup taken before: db-backups/backup-2026-11-29_133633 (restore: db/backup/README.md).
-- Run with DbScriptTool (one transaction; -Ddb.script.dry-run=true rolls back), or in the Supabase SQL editor after
-- "set search_path to logistics;". The checks at the end abort the whole script if anything is not as expected.

-- what stays ---------------------------------------------------------------------------------------------------------
create temp table keep_booking on commit drop as
    select id from booking where booking_number in ('BKG-MAIN-2026-000038', 'BKG-MAIN-2026-000039');

do $$ begin
    if (select count(*) from keep_booking) <> 2 then
        raise exception 'The two sample bookings were not both found; nothing was changed';
    end if;
end $$;

create temp table keep_bundle on commit drop as
    select distinct bundle_id as id from booking_line where booking_id in (select id from keep_booking) and bundle_id is not null;

create temp table keep_package on commit drop as
    select package_id as id from booking_line where booking_id in (select id from keep_booking) and package_id is not null
    union
    select package_id from bundle_package where bundle_id in (select id from keep_bundle);

create temp table keep_shipment on commit drop as
    select id from shipment where booking_id in (select id from keep_booking);
create temp table keep_invoice on commit drop as
    select id from invoice where booking_id in (select id from keep_booking);
create temp table keep_payment on commit drop as
    select id from payment where booking_id in (select id from keep_booking);

-- loose the links between records that point at each other ----------------------------------------------------------
update package set booking_id = null where booking_id is not null and booking_id not in (select id from keep_booking);
update package set bundle_id = null where bundle_id is not null and bundle_id not in (select id from keep_bundle);
update bundle set booking_id = null where booking_id is not null and booking_id not in (select id from keep_booking);
update booking set package_id = null, bundle_id = null where id not in (select id from keep_booking);
update payment set refund_of = null where id not in (select id from keep_payment);

-- finance, then shipments, then bookings, bundles, packages (child rows go by ON DELETE CASCADE) ---------------------
delete from payment where id not in (select id from keep_payment);               -- + payment_receipt
delete from invoice where id not in (select id from keep_invoice);               -- + invoice_item, invoice_file, invoice_history
delete from shipment where id not in (select id from keep_shipment);             -- + shipment_event, shipment_item, shipment_proof
delete from shipment_event where booking_id not in (select id from keep_booking);
delete from shipment_item where booking_id not in (select id from keep_booking);
delete from booking where id not in (select id from keep_booking);               -- + booking_line, booking_history
delete from bundle_package where bundle_id not in (select id from keep_bundle) or package_id not in (select id from keep_package);
delete from bundle where id not in (select id from keep_bundle);                 -- + bundle_history
delete from package where id not in (select id from keep_package);               -- + package_history, package_leg

-- housekeeping -------------------------------------------------------------------------------------------------------
delete from audit_log
where (entity_type = 'Booking'  and entity_id not in (select id from keep_booking))
   or (entity_type = 'Package'  and entity_id not in (select id from keep_package))
   or (entity_type = 'Bundle'   and entity_id not in (select id from keep_bundle))
   or (entity_type = 'Shipment' and entity_id not in (select id from keep_shipment))
   or (entity_type = 'Invoice'  and entity_id not in (select id from keep_invoice))
   or (entity_type = 'Payment'  and entity_id not in (select id from keep_payment));
delete from refresh_token where revoked or expires_at < now();

-- checks: anything unexpected undoes the whole script ---------------------------------------------------------------
do $$ begin
    if (select count(*) from booking) <> 2 then raise exception 'bookings left: %', (select count(*) from booking); end if;
    if (select count(*) from shipment) <> 2 then raise exception 'shipments left: %', (select count(*) from shipment); end if;
    if exists (select 1 from package where id not in (select id from keep_package)) then raise exception 'stray packages left'; end if;
    if exists (select 1 from invoice where booking_id not in (select id from booking)) then raise exception 'invoice without booking'; end if;
    if exists (select 1 from booking_line l where not exists (select 1 from package p where p.id = l.package_id) and l.package_id is not null)
        then raise exception 'booking line without package'; end if;
    if (select count(*) from brand) < 1 or (select count(*) from app_user) < 1 or (select count(*) from station) < 1
        then raise exception 'set-up data missing'; end if;
end $$;
