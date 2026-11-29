/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.security;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The portal's menus and sub-menus with their checkpoint numbers, kept in the menu_item table at start-up
 * (MenuBootstrap), as in Company Portal. A new page gets a line here, an Angular route, and a @Checkpoint on its API.
 * My profile and Notifications are always available and are not listed.
 */
public final class Menus {

    public static final String HOME = "HOME";
    public static final String PARTNERS = "PARTNERS";
    public static final String PARTNER_EDIT = "PARTNER_EDIT";
    public static final String FLEET = "FLEET";
    public static final String CREW = "CREW";
    public static final String STATIONS = "STATIONS";
    public static final String LIVE_MAP = "LIVE_MAP";
    public static final String TRANSFER_EDIT = "TRANSFER_EDIT";
    public static final String TRACKER = "TRACKER";
    public static final String WAREHOUSES = "WAREHOUSES";
    public static final String PRODUCTS = "PRODUCTS";
    public static final String INVENTORY = "INVENTORY";
    public static final String WAREHOUSE_EDIT = "WAREHOUSE_EDIT";
    public static final String STOCK_MOVE = "STOCK_MOVE";
    public static final String PRICING = "PRICING";
    public static final String PRICING_EDIT = "PRICING_EDIT";
    public static final String PACKAGES = "PACKAGES";
    public static final String PACKAGE_EDIT = "PACKAGE_EDIT";
    public static final String PACKAGE_SCAN = "PACKAGE_SCAN";
    public static final String BUNDLES = "BUNDLES";
    public static final String BUNDLE_EDIT = "BUNDLE_EDIT";
    public static final String BUNDLE_SHARE = "BUNDLE_SHARE";
    public static final String BOOKINGS = "BOOKINGS";
    public static final String BOOKING_EDIT = "BOOKING_EDIT";
    public static final String BOOKING_CONFIRM = "BOOKING_CONFIRM";
    public static final String SHIPMENTS = "SHIPMENTS";
    public static final String SHIPMENT_UPDATE = "SHIPMENT_UPDATE";
    public static final String SHIPMENT_EDIT = "SHIPMENT_EDIT";
    public static final String SHIPMENT_TRACK = "SHIPMENT_TRACK";
    public static final String INVOICES = "INVOICES";
    public static final String INVOICE_EDIT = "INVOICE_EDIT";
    public static final String PAYMENTS = "PAYMENTS";
    public static final String PAYMENT_EDIT = "PAYMENT_EDIT";
    public static final String PAY_ONLINE = "PAY_ONLINE";
    public static final String BRANDS = "BRANDS";
    public static final String USERS = "USERS";
    public static final String MENU_ACCESS = "MENU_ACCESS";
    public static final String CONFIG = "CONFIG";
    public static final String AUDIT = "AUDIT";

    /** Sub-menus a tick on their parent does not give: each needs its own tick. */
    public static final Set<String> OWN_TICK = Set.of(TRACKER, BUNDLE_SHARE);

    /** Menus never given to customers, agents and drivers. */
    public static final String ADMIN_GROUP = "ADMIN";

    public record Def(String code, String name, String description, int checkpoint, String parent, String path, String icon) {
    }

    public static final List<Def> CATALOG = List.of(
            new Def(HOME, "Home", "The brand's page: who we are, how to reach us and what we run", 1000, null, "/portal/home", "pi-home"),

            new Def("CUSTOMERS", "Customers", "Customers, agents, carriers and vendors with their bank details", 2000, null, null, "pi-users"),
            new Def(PARTNERS, "Customers", "Customers, agents, carriers and vendors", 2001, "CUSTOMERS", "/portal/customers", "pi-users"),
            new Def(PARTNER_EDIT, "Add & change customers", "Add and change customers and partners with their bank details", 2002, "CUSTOMERS", null, "pi-pencil"),

            new Def("TRANSFER", "Transfer", "The fleet of every kind (ship, truck, car, aircraft, train, bike...), its crew and the stations", 3000, null, null, "pi-truck"),
            new Def(FLEET, "Fleet", "Fleet units with identifiers, trackers, capacity, insurance, registration and permits", 3001, "TRANSFER", "/portal/transfer/fleet", "pi-car"),
            new Def(CREW, "Crew", "Drivers, captains, pilots and loco pilots with licences, health and their fleet unit", 3002, "TRANSFER", "/portal/transfer/crew", "pi-id-card"),
            new Def(STATIONS, "Stations", "Sea ports, airports, train stations, bus stops, hubs and warehouses with map positions", 3003, "TRANSFER", "/portal/transfer/stations", "pi-map"),
            new Def(LIVE_MAP, "Live map", "Where the fleet is, from its trackers", 3004, "TRANSFER", "/portal/transfer/live-map", "pi-map-marker"),
            new Def(TRANSFER_EDIT, "Add & change fleet, crew and stations", "Add and change fleet units, crew and stations", 3005, "TRANSFER", null, "pi-pencil"),
            new Def(TRACKER, "Tracker tokens & history", "Issue tokens for GPS / AIS trackers and see a unit's route history; its own tick", 3006, "TRANSFER", null, "pi-key"),

            new Def("WAREHOUSE", "Warehouse", "Warehouses, products and inventory", 4000, null, null, "pi-building"),
            new Def(WAREHOUSES, "Warehouses", "Warehouses with their station, capacity and manager", 4001, "WAREHOUSE", "/portal/warehouse/warehouses", "pi-building"),
            new Def(PRODUCTS, "Products", "Products with manufacturer and kind of cargo", 4002, "WAREHOUSE", "/portal/warehouse/products", "pi-tags"),
            new Def(INVENTORY, "Inventory", "Stock per warehouse and SKU with weight, volume, price and restock dates", 4003, "WAREHOUSE", "/portal/warehouse/inventory", "pi-th-large"),
            new Def(WAREHOUSE_EDIT, "Add & change warehouses and products", "Add and change warehouses, products and inventory lines", 4004, "WAREHOUSE", null, "pi-pencil"),
            new Def(STOCK_MOVE, "Restock & issue", "Restock, issue and correct stock", 4005, "WAREHOUSE", null, "pi-arrow-right-arrow-left"),

            new Def(PRICING, "Pricing", "Rate rules per brand, type of transfer, kind of unit and courier dates; finds the best price", 5000, null, "/portal/pricing", "pi-calculator"),
            new Def(PRICING_EDIT, "Add & change rate rules", "Add and change pricing rules", 5001, PRICING, null, "pi-pencil"),

            new Def("PACKAGING", "Packaging", "Packages with their QR codes, parties, route and charge", 6000, null, null, "pi-box"),
            new Def(PACKAGES, "Packages", "Every package with its parties, route, schedule and charge; print QR labels", 6001, "PACKAGING", "/portal/packaging/packages", "pi-box"),
            new Def(PACKAGE_EDIT, "Add & change packages", "Register packages, change their route and price them by hand or from the rate cards", 6002, "PACKAGING", null, "pi-pencil"),
            new Def(PACKAGE_SCAN, "Scan packages & bundles", "Scan a package's or bundle's QR code or barcode (camera, scanner gun or typing) to see it", 6003, "PACKAGING", "/portal/packaging/scan", "pi-qrcode"),
            new Def(BUNDLES, "Bundles", "Packages moved together under one bundle ID and QR code, with their totals", 6004, "PACKAGING", "/portal/packaging/bundles", "pi-objects-column"),
            new Def(BUNDLE_EDIT, "Add & change bundles", "Create bundles, add and remove packages, close, reopen and cancel bundles", 6005, "PACKAGING", null, "pi-pencil"),
            new Def(BUNDLE_SHARE, "Share packages between bundles", "Put a package in a second active bundle; its own tick", 6006, "PACKAGING", null, "pi-clone"),

            new Def("BOOKING", "Bookings", "Bookings of packages and bundles with their tracking IDs, cost, invoices and payments", 7000, null, null, "pi-book"),
            new Def(BOOKINGS, "Bookings", "Every booking with its packages and bundles, tracking ID, cost, invoice and payment status", 7001, "BOOKING", "/portal/bookings", "pi-book"),
            new Def(BOOKING_EDIT, "Add & change bookings", "Book packages and bundles for a customer and change bookings before the shipment is confirmed", 7002, "BOOKING", null, "pi-pencil"),
            new Def(BOOKING_CONFIRM, "Confirm & cancel bookings", "Confirm the shipment (locks the booking) or cancel a booking", 7003, "BOOKING", null, "pi-check-circle"),

            new Def("SHIPMENT", "Shipments", "The journey of every confirmed booking, station by station", 7500, null, null, "pi-truck"),
            new Def(SHIPMENTS, "Shipments", "Every shipment with its tracking ID, fleet, crew, current station, status and history", 7501, "SHIPMENT", "/portal/shipments", "pi-send"),
            new Def(SHIPMENT_UPDATE, "Station updates & scanning", "Scan or type a code at a station and add the shipment's update; the station's own log", 7502, "SHIPMENT", "/portal/shipments/scan", "pi-qrcode"),
            new Def(SHIPMENT_TRACK, "Track shipments", "Find a shipment by tracking ID, booking, package or bundle and follow its journey step by step; customers see their own", 7503, "SHIPMENT", "/portal/shipments/track", "pi-map-marker"),
            new Def(SHIPMENT_EDIT, "Assign fleet & crew", "Set a shipment's fleet unit, crew, start and remarks; start shipments of older confirmed bookings", 7504, "SHIPMENT", null, "pi-pencil"),

            new Def("FINANCE", "Finance", "Invoices against bookings, payments and refunds, online payment through Razorpay", 8000, null, null, "pi-wallet"),
            new Def(INVOICES, "Invoices", "Every invoice with its booking, charges, PDF and uploaded documents, and what is paid", 8001, "FINANCE", "/portal/finance/invoices", "pi-file"),
            new Def(INVOICE_EDIT, "Generate & change invoices", "Generate invoices for bookings, upload invoices made elsewhere, change and cancel invoices", 8002, "FINANCE", null, "pi-pencil"),
            new Def(PAYMENTS, "Payment history", "Every payment and refund against bookings and invoices, with receipts", 8003, "FINANCE", "/portal/finance/payments", "pi-history"),
            new Def(PAYMENT_EDIT, "Record payments & refunds", "Record payments received, upload receipts and give refunds", 8004, "FINANCE", null, "pi-money-bill"),
            new Def(PAY_ONLINE, "Take online payments", "Take card and UPI payments through the brand's Razorpay account", 8005, "FINANCE", null, "pi-credit-card"),

            new Def(ADMIN_GROUP, "Administration", "Brands, users, menu access and the owner's lists", 9000, null, null, "pi-cog"),
            new Def(BRANDS, "Brands", "The company's brands with their details, bank account and colours", 9001, ADMIN_GROUP, "/portal/admin/brands", "pi-palette"),
            new Def(USERS, "Users", "Sign-ins: owners, admins, employees, customers, agents and drivers", 9002, ADMIN_GROUP, "/portal/admin/users", "pi-user-edit"),
            new Def(MENU_ACCESS, "Menu access", "Which menus each user category and person may open", 9003, ADMIN_GROUP, "/portal/admin/menu-access", "pi-key"),
            new Def(CONFIG, "Kinds of unit & cargo", "The owner's lists: kinds of fleet unit (air, sea, land) and kinds of cargo with their hazards", 9004, ADMIN_GROUP, "/portal/admin/kinds", "pi-sliders-h"),
            new Def(AUDIT, "Audit trail", "Every change to every record: who made it, when, from where, and what it was before and after", 9005, ADMIN_GROUP, "/portal/admin/audit", "pi-history"));

    /**
     * What each user category gets in a new company (changed later on the Menu access page). Owners: everything.
     * Checkpoints of menus still to come (packaging 6000, bookings 7000, shipments 7500, finance 8000, overview 1100,
     * reports 8800) are listed already so new companies have them when those menus arrive.
     */
    public static final Map<String, List<String>> DEFAULTS = Map.of(
            "ADMIN", List.of("*"),
            "EMPLOYEE", List.of("1000", "1100", "2001", "3001", "3002", "3003", "3004", "4001", "4002", "4003", "5000", "6000", "7000", "7500", "8800"),
            "CUSTOMER", List.of("1000", "7001", "7503", "8001"),
            "AGENT", List.of("1000", "7001", "7502", "7503"),
            "DRIVER", List.of("1000", "7502", "7503"));

    private Menus() {
    }
}
