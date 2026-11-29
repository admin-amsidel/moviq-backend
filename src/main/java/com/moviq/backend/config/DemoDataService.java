/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.config;

import com.moviq.backend.dto.BrandDtos.BrandRequest;
import com.moviq.backend.dto.PartnerDtos.PartnerDto;
import com.moviq.backend.dto.PartnerDtos.PartnerRequest;
import com.moviq.backend.dto.PricingDtos.PricingRuleRequest;
import com.moviq.backend.dto.TransferDtos.CrewDto;
import com.moviq.backend.dto.TransferDtos.CrewRequest;
import com.moviq.backend.dto.TransferDtos.FleetDto;
import com.moviq.backend.dto.TransferDtos.FleetRequest;
import com.moviq.backend.dto.TransferDtos.StationRequest;
import com.moviq.backend.dto.WarehouseDtos.InventoryRequest;
import com.moviq.backend.dto.WarehouseDtos.ProductDto;
import com.moviq.backend.dto.WarehouseDtos.ProductRequest;
import com.moviq.backend.dto.WarehouseDtos.WarehouseDto;
import com.moviq.backend.dto.WarehouseDtos.WarehouseRequest;
import com.moviq.backend.entity.AccessSubject;
import com.moviq.backend.entity.AppUser;
import com.moviq.backend.entity.Brand;
import com.moviq.backend.entity.CrewRole;
import com.moviq.backend.entity.CrewStatus;
import com.moviq.backend.entity.Fleet;
import com.moviq.backend.entity.FleetStatus;
import com.moviq.backend.entity.HealthStatus;
import com.moviq.backend.entity.PartnerType;
import com.moviq.backend.entity.Role;
import com.moviq.backend.entity.StationType;
import com.moviq.backend.entity.TransferMode;
import com.moviq.backend.entity.WarehouseType;
import com.moviq.backend.entity.WeightUnit;
import com.moviq.backend.repository.AppUserRepository;
import com.moviq.backend.repository.BrandRepository;
import com.moviq.backend.repository.CrewRepository;
import com.moviq.backend.repository.FleetRepository;
import com.moviq.backend.security.CurrentUser;
import com.moviq.backend.service.BrandService;
import com.moviq.backend.service.CrewService;
import com.moviq.backend.service.FleetService;
import com.moviq.backend.service.InventoryService;
import com.moviq.backend.service.MenuAccessService;
import com.moviq.backend.service.PartnerService;
import com.moviq.backend.service.PricingService;
import com.moviq.backend.service.ProductService;
import com.moviq.backend.service.StationService;
import com.moviq.backend.service.WarehouseService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Demo data created through the real services, so it follows every business rule: two brands with their details and
 * bank accounts, customers and partners with bank details, a fleet of every kind (ship, truck, car, aircraft, train,
 * bike, bus, barge) with crew, stations, warehouses, products, inventory and pricing rules, and a sign-in per category.
 */
@Service
@RequiredArgsConstructor
public class DemoDataService {

    private final BrandService brandService;
    private final BrandRepository brands;
    private final StationService stations;
    private final PartnerService partners;
    private final FleetService fleet;
    private final FleetRepository fleetRepository;
    private final CrewService crew;
    private final CrewRepository crewRepository;
    private final WarehouseService warehouses;
    private final ProductService products;
    private final InventoryService inventory;
    private final PricingService pricing;
    private final MenuAccessService menuAccess;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties props;

    @Transactional
    public void load(UUID companyId, UUID mainBrand) {
        CurrentUser me = CurrentUser.get();
        Brand main = brands.findById(mainBrand).orElseThrow();
        brandService.save(me, mainBrand, new BrandRequest("MAIN", main.getName(), true, "Freight & warehousing",
                "Road, rail, sea and air freight with warehousing across India and the Gulf",
                "We move containers, pallets and parcels from our Bhiwandi hub to ports, airports and cities across India, with "
                        + "bonded and cold storage, our own fleet of trucks, a feeder vessel, a cargo aircraft and rail rakes.",
                "Plot 12, Bhiwandi Logistics Park, Mumbai 421302", "27AAACA1234B1Z5", "+91 22 4000 1200", "hello@amsidel.example.com",
                "www.amsidel.example.com", "INR", null, "Asia/Kolkata", "Sibin James, Anu Thomas", LocalDate.now().minusYears(6),
                "HDFC Bank", "Amsidel Logistics Pvt Ltd", "50200012345678", "HDFC0000123", "amsidel@hdfcbank", null, null));
        UUID express = brandService.save(me, null, new BrandRequest("EXP", "Amsidel Express", true, "Express & cold chain",
                "Same-day and next-day express in South India",
                "Express parcels by bike, van and air, and temperature-controlled food and pharma by reefer and rail from Chennai.",
                "Ennore High Road, Chennai 600057", "33AAACA1234B1Z9", "+91 44 4000 3300", "express@amsidel.example.com",
                "express.amsidel.example.com", "INR", "EARTH", "Asia/Kolkata", "Lakshmi Prasad", LocalDate.now().minusYears(2),
                "Axis Bank", "Amsidel Express", "921020012345678", "UTIB0000048", "amsidelexpress@axisbank", null, null)).id();
        stations.seedDefaults(companyId, express);

        // customers, agents, carriers and vendors with bank details
        List<PartnerDto> customers = new ArrayList<>();
        customers.add(partner(mainBrand, "Bluewave Retail Pvt Ltd", PartnerType.CUSTOMER, "Anita Rao", "Mumbai", "ICICI Bank", "ICIC0000004"));
        customers.add(partner(mainBrand, "Spice Route Exports", PartnerType.CUSTOMER, "Rahul Menon", "Kochi", "Federal Bank", "FDRL0001001"));
        customers.add(partner(mainBrand, "Northstar Electronics", PartnerType.CUSTOMER, "Vikram Shah", "Delhi", "SBI", "SBIN0000691"));
        customers.add(partner(express, "Coastal Foods Co", PartnerType.CUSTOMER, "Fatima Khan", "Chennai", "Indian Bank", "IDIB000C032"));
        customers.add(partner(express, "GreenLeaf Pharma", PartnerType.CUSTOMER, "Dr. Meera Iyer", "Hyderabad", "HDFC Bank", "HDFC0000521"));
        PartnerDto agent = partner(mainBrand, "Gulf Bridge Agency", PartnerType.AGENT, "Omar Haddad", "Dubai", "Emirates NBD", null);
        UUID maersk = partner(mainBrand, "Maersk Line India", PartnerType.CARRIER, "Bookings Desk", "Mumbai", "Citibank", "CITI0100000").id();
        partner(mainBrand, "Highway Haulers", PartnerType.VENDOR, "Ramesh Gupta", "Ahmedabad", "Kotak Mahindra Bank", "KKBK0000646");
        partner(express, "Chennai Cold Boxes", PartnerType.VENDOR, "S. Murali", "Chennai", "Canara Bank", "CNRB0000901");

        // warehouses on the map as stations
        UUID whMumStation = stations.save(null, new StationRequest("WH-MUM", "Bhiwandi Distribution Centre", StationType.WAREHOUSE,
                "Plot 12, Bhiwandi Logistics Park", "Mumbai", "India", 19.2967, 73.0631, true, mainBrand)).id();
        UUID whMaaStation = stations.save(null, new StationRequest("WH-MAA", "Chennai Cold Store", StationType.WAREHOUSE,
                "Ennore High Road", "Chennai", "India", 13.2100, 80.3200, true, express)).id();
        WarehouseDto whMum = warehouses.save(null, new WarehouseRequest("WH-MUM", "Bhiwandi Distribution Centre", WarehouseType.GENERAL,
                "Plot 12, Bhiwandi Logistics Park", "Mumbai", "India", whMumStation, new BigDecimal("12000"), "Suresh Nair", "+91 22 4000 1201", true, mainBrand));
        WarehouseDto whBond = warehouses.save(null, new WarehouseRequest("WH-NSA", "Nhava Sheva Bonded Store", WarehouseType.BONDED,
                "JNPT road, Uran", "Mumbai", "India", null, new BigDecimal("4500"), "Kavita Rane", "+91 22 4000 1250", true, mainBrand));
        WarehouseDto whMaa = warehouses.save(null, new WarehouseRequest("WH-MAA", "Chennai Cold Store", WarehouseType.COLD_STORAGE,
                "Ennore High Road", "Chennai", "India", whMaaStation, new BigDecimal("3000"), "Lakshmi Prasad", "+91 44 4000 3301", true, express));

        // products with kinds of cargo
        record P(UUID brand, String code, String name, String maker, String kind) {
        }
        List<P> catalogue = List.of(
                new P(mainBrand, "ELC-TV55", "55in LED Television", "Sony India", "ELECTRONICS"),
                new P(mainBrand, "ELC-LAP14", "14in Laptop", "Dell Technologies", "ELECTRONICS"),
                new P(mainBrand, "RET-SHOE", "Running Shoes (carton)", "Bata India", "GENERAL"),
                new P(mainBrand, "AUT-BRK01", "Brake Pad Set", "Bosch Ltd", "METAL"),
                new P(mainBrand, "LUB-20W50", "Engine Oil 20W-50 (drum)", "Castrol India", "OIL"),
                new P(mainBrand, "CEM-OPC53", "Cement OPC 53 (bag)", "UltraTech", "POWDER"),
                new P(mainBrand, "SOL-IPA", "Isopropyl Alcohol (drum)", "Deepak Fertilisers", "FLAMMABLE_LIQUID"),
                new P(mainBrand, "GLS-SET", "Glassware set (crate)", "Borosil", "FRAGILE"),
                new P(express, "PHA-PARA500", "Paracetamol 500mg (case)", "Cipla", "PHARMA"),
                new P(express, "FOD-PRAWN", "Frozen Prawns (carton)", "Coastal Foods Co", "PERISHABLE"),
                new P(express, "LIV-CRAB", "Live Mud Crabs (box)", "Pulicat Fisheries", "LIVE_ANIMALS"),
                new P(express, "DOC-PACK", "Document envelope", "-", "DOCUMENTS"));
        List<ProductDto> made = new ArrayList<>();
        for (P p : catalogue) {
            made.add(products.save(null, new ProductRequest(p.code(), p.name(), p.maker(), p.kind(), null, true, p.brand())));
        }

        // inventory: weight, volume, price per unit; some below their reorder level
        String[][] stock = {
            // product, warehouse, uom, qty, kg, m3, price, reorder
            {"ELC-TV55", "MUM", "PCS", "88", "18.5", "0.25", "42000", "40"},
            {"ELC-LAP14", "MUM", "PCS", "150", "2.1", "0.02", "55000", "60"},
            {"RET-SHOE", "MUM", "CTN", "125", "9", "0.08", "6500", "50"},
            {"AUT-BRK01", "MUM", "BOX", "375", "3.2", "0.01", "1800", "150"},
            {"LUB-20W50", "NSA", "LTR", "40", "200", "0.22", "52000", "80"},
            {"CEM-OPC53", "MUM", "BAG", "900", "50", "0.035", "380", "500"},
            {"SOL-IPA", "NSA", "LTR", "12", "160", "0.2", "21000", "20"},
            {"GLS-SET", "MUM", "CTN", "60", "12", "0.06", "2400", "30"},
            {"PHA-PARA500", "MAA", "BOX", "250", "6", "0.03", "3200", "100"},
            {"FOD-PRAWN", "MAA", "CTN", "180", "10", "0.04", "4200", "200"},
        };
        for (String[] s : stock) {
            ProductDto p = made.stream().filter(x -> x.code().equals(s[0])).findFirst().orElseThrow();
            WarehouseDto w = s[1].equals("MUM") ? whMum : s[1].equals("NSA") ? whBond : whMaa;
            inventory.save(null, new InventoryRequest(w.id(), p.id(), null, s[2], new BigDecimal(s[3]), new BigDecimal(s[4]),
                    new BigDecimal(s[5]), new BigDecimal(s[6]), null, new BigDecimal(s[7]), true));
        }

        // the fleet: every kind of transport, with its papers
        record U(UUID brand, String kind, String name, String reg, String tracker, String cap, WeightUnit unit, String cbm, String insurer,
                 int insuranceMonths, int ageYears, String permit, String phone, String remarks) {
        }
        List<U> units = List.of(
                new U(mainBrand, "CONTAINER_TRUCK", "Tata Signa 4825", "MH04AB1234", "GPS-1001", "25000", WeightUnit.KG, "60", "ICICI Lombard", 8, 3, "NP-MH-2291", "+91 98200 01000", "40ft container chassis"),
                new U(mainBrand, "TRUCK", "Ashok Leyland Ecomet 1615", "MH12CD5678", "GPS-1002", "16000", WeightUnit.KG, "45", "New India Assurance", 14, 2, "NP-MH-1882", "+91 98200 01001", null),
                new U(mainBrand, "VAN", "Tata Ace Gold", "MH01EF9012", "GPS-1003", "750", WeightUnit.KG, "4", "Bajaj Allianz", 1, 1, null, "+91 98200 01002", "Insurance renews this month"),
                new U(mainBrand, "CAR", "Toyota Innova (courier)", "MH02GH3456", "GPS-1004", "400", WeightUnit.KG, "2", "HDFC Ergo", 10, 2, "TP-MH-7781", "+91 98200 01003", "Taxi permit for document runs"),
                new U(mainBrand, "BIKE", "Bajaj Pulsar (courier)", "MH03JK7890", "GPS-1005", "40", WeightUnit.KG, "0.1", "Digit", 6, 1, null, "+91 98200 01004", null),
                new U(mainBrand, "CONTAINER_SHIP", "MV Amsidel Star", "IMO 9811000", "AIS-419001234", "48500000", WeightUnit.LB, "95000", "Gard P&I", 11, 9, null, "+91 22 4000 1290", "1700 TEU feeder, Nhava Sheva - Jebel Ali"),
                new U(mainBrand, "CARGO_AIRCRAFT", "Amsidel Cargo 1", "VT-AMX", "ADSB-8015A2", "23000", WeightUnit.KG, "140", "Tata AIG", 9, 7, null, "+91 22 4000 1295", "Boeing 737-800BCF"),
                new U(mainBrand, "CONTAINER_TRAIN", "Container rake 12", "CONCOR 40112", "GPS-1008", "2600000", WeightUnit.KG, "4500", "Oriental Insurance", 12, 5, null, "+91 11 4000 1100", null),
                new U(mainBrand, "BARGE", "Barge Sagar 7", "MH-BRG-07", "AIS-419007777", "1500000", WeightUnit.KG, "2000", "United India", 5, 12, null, "+91 22 4000 1296", null),
                new U(express, "REEFER", "Tata Ultra reefer", "TN09LM2345", "GPS-2001", "9000", WeightUnit.KG, "40", "ICICI Lombard", 7, 2, "NP-TN-0912", "+91 98400 02000", "-18 C to +4 C"),
                new U(express, "BIKE", "TVS Apache (express)", "TN10NP6789", "GPS-2002", "35", WeightUnit.KG, "0.1", "Digit", 13, 1, null, "+91 98400 02001", null),
                new U(express, "BUS", "Ashok Leyland parcel bus", "TN11QR1122", "GPS-2003", "3000", WeightUnit.KG, "25", "New India Assurance", 4, 4, "CP-TN-5501", "+91 98400 02002", "Overnight parcels Chennai - Bengaluru"),
                new U(express, "FREIGHT_TRAIN", "Southern freight 3", "SR 50771", "GPS-2004", "3000000", WeightUnit.KG, "5000", "Oriental Insurance", 10, 6, null, "+91 44 4000 3390", null));
        List<FleetDto> fleetUnits = new ArrayList<>();
        int n = 0;
        for (U u : units) {
            FleetDto f = fleet.save(null, new FleetRequest(null, u.kind(), u.name(), u.reg(), u.tracker(), new BigDecimal(u.cap()), u.unit(),
                    new BigDecimal(u.cbm()), n == 4 ? FleetStatus.MAINTENANCE : FleetStatus.AVAILABLE, true, "POL-" + (720100 + n), LocalDate.now().plusMonths(u.insuranceMonths()),
                    LocalDate.now().minusYears(u.ageYears()), u.permit(), u.phone(), u.remarks(), u.brand()));
            fleetUnits.add(f);
            String[] at = POSITIONS[n % POSITIONS.length];
            Fleet entity = fleetRepository.findById(f.id()).orElseThrow();
            entity.setLastLatitude(Double.parseDouble(at[0]));
            entity.setLastLongitude(Double.parseDouble(at[1]));
            entity.setLastSpeed(n % 3 == 0 ? 0.0 : 38.0);
            entity.setLastHeading(90.0);
            entity.setLastSeenAt(Instant.now().minusSeconds(n % 4 == 3 ? 7200 : 120));
            n++;
        }

        // crew for each unit, with licence, health and experience
        record C(String name, CrewRole role, String licence, int age, int experience, HealthStatus health, int licenceYearsLeft) {
        }
        List<C> people = List.of(
                new C("Arjun Singh", CrewRole.DRIVER, "MH04 20150012345", 38, 14, HealthStatus.FIT, 3),
                new C("Mohammed Rafi", CrewRole.DRIVER, "MH12 20170045678", 34, 9, HealthStatus.FIT, 1),
                new C("Prakash Kumar", CrewRole.DRIVER, "MH01 20190078901", 29, 6, HealthStatus.RESTRICTED, 0),
                new C("Deepa Thomas", CrewRole.DRIVER, "MH02 20180011223", 31, 7, HealthStatus.FIT, 4),
                new C("Imran Shaikh", CrewRole.DRIVER, "MH03 20210033445", 24, 3, HealthStatus.FIT, 6),
                new C("Capt. Rohan Mehta", CrewRole.CAPTAIN, "CoC MAS-4411", 46, 22, HealthStatus.FIT, 2),
                new C("Capt. Neeraj Kapoor", CrewRole.PILOT, "ATPL 7781", 44, 18, HealthStatus.FIT, 1),
                new C("Suresh Yadav", CrewRole.LOCO_PILOT, "LP NR-2290", 41, 16, HealthStatus.FIT, 3),
                new C("Anil Koli", CrewRole.BOATMAN, "IV MAH-118", 39, 15, HealthStatus.UNDER_TREATMENT, 2),
                new C("Karthik Raja", CrewRole.DRIVER, "TN09 20160056789", 36, 12, HealthStatus.FIT, 2),
                new C("Joseph Mathew", CrewRole.DRIVER, "TN10 20200067890", 27, 5, HealthStatus.FIT, 5),
                new C("Selvam R", CrewRole.DRIVER, "TN11 20140022331", 48, 24, HealthStatus.FIT, 1),
                new C("Murugan S", CrewRole.LOCO_PILOT, "LP SR-1172", 43, 17, HealthStatus.FIT, 4));
        List<CrewDto> crewMembers = new ArrayList<>();
        for (int i = 0; i < people.size(); i++) {
            C c = people.get(i);
            FleetDto f = fleetUnits.get(i);
            LocalDate from = LocalDate.now().minusYears(c.experience());
            crewMembers.add(crew.save(null, new CrewRequest(null, c.name(), "+91 98" + (200 + i) + "0 1" + (1000 + i), null,
                    LocalDate.now().minusYears(c.age()).minusDays(37L * i), c.role(), c.licence(), from,
                    c.licenceYearsLeft() == 0 ? LocalDate.now().plusDays(20) : LocalDate.now().plusYears(c.licenceYearsLeft()), c.health(),
                    LocalDate.now().minusMonths(2 + i % 8), f.unitKind(), f.id(), new BigDecimal(c.experience()),
                    LocalDate.now().minusYears(Math.min(c.experience(), 4)).minusMonths(i), CrewStatus.AVAILABLE, true, null, null, f.brandId())));
        }

        // pricing: per brand, type of transfer, kind of unit and courier dates
        LocalDate today = LocalDate.now();
        pricing.save(null, rule(mainBrand, "Road - container truck", TransferMode.ROAD, "CONTAINER_TRUCK", null, null, "4.5", "900", "800", "600", "6000", "8000"));
        pricing.save(null, rule(mainBrand, "Road - any truck", TransferMode.ROAD, null, null, null, "5.2", "1100", "800", "600", "4500", "5000"));
        pricing.save(null, rule(mainBrand, "Road - festive season", TransferMode.ROAD, null, today.minusDays(5), today.plusDays(25), "6.0", "1300", "1000", "800", "5000", "6000"));
        pricing.save(null, rule(mainBrand, "Sea - Nhava Sheva to Gulf", TransferMode.SEA, "CONTAINER_SHIP", null, null, "1.8", "650", "1500", "1200", "25000", "30000"));
        // a provider's own contract rate: fits only when that courier / service provider is chosen
        pricing.save(null, withCarrier(rule(mainBrand, "Sea - Maersk contract", TransferMode.SEA, "CONTAINER_SHIP", null, null, "1.6", "600", "1400", "1100", "22000", "28000"), maersk));
        pricing.save(null, rule(mainBrand, "Air - Mumbai international", TransferMode.AIR, "CARGO_AIRCRAFT", null, null, "68", "0", "1200", "900", "3500", "6000"));
        pricing.save(null, rule(mainBrand, "Rail - container rake", TransferMode.RAIL, null, null, null, "2.4", "500", "700", "500", "8000", "10000"));
        pricing.save(null, rule(mainBrand, "Courier - city bike", TransferMode.COURIER, "BIKE", null, null, "18", "0", "50", "0", "120", "150"));
        pricing.save(null, rule(express, "Express road - reefer", TransferMode.ROAD, "REEFER", null, null, "8.5", "1600", "1200", "800", "3000", "4000"));
        pricing.save(null, rule(express, "Express courier - bike", TransferMode.COURIER, "BIKE", null, null, "22", "0", "40", "0", "90", "120"));
        pricing.save(null, rule(express, "Express rail - Chennai to Delhi", TransferMode.RAIL, "FREIGHT_TRAIN", today, today.plusMonths(6), "3.1", "600", "900", "600", "6000", "7000"));

        demoUsers(companyId, mainBrand, express, customers.getFirst().id(), agent.id(), crewMembers.getFirst().id());
    }

    private PartnerDto partner(UUID brand, String name, PartnerType type, String contact, String city, String bank, String ifsc) {
        String slug = name.toLowerCase().replaceAll("[^a-z]+", "");
        boolean abroad = city.equals("Dubai") || city.equals("Singapore");
        return partners.save(null, new PartnerRequest(name, type, "CORPORATE", contact,
                "ops@" + slug.substring(0, Math.min(slug.length(), 14)) + ".example.com", "+91 22 5555 " + (1000 + name.length()),
                type == PartnerType.CUSTOMER ? "27AAACB" + (1000 + name.length()) + "Z5" : null, "CIN-U" + (50000 + name.length() * 37),
                "Business park, " + city, city, abroad ? (city.equals("Dubai") ? "UAE" : "Singapore") : "India",
                type == PartnerType.CUSTOMER ? new BigDecimal("500000") : null, type == PartnerType.CUSTOMER ? 30 : null,
                type == PartnerType.AGENT ? new BigDecimal("5") : null, type == PartnerType.AGENT ? "Middle East" : null,
                bank, name, ifsc == null ? null : String.valueOf(10_000_000_000L + Math.abs(name.hashCode() % 900_000_000L)), ifsc,
                ifsc == null ? null : slug.substring(0, Math.min(slug.length(), 10)) + "@upi", null, true, brand));
    }

    private static PricingRuleRequest rule(UUID brand, String name, TransferMode mode, String kind, LocalDate from, LocalDate to, String perKg,
            String perCbm, String packing, String labour, String transport, String min) {
        return new PricingRuleRequest(name, mode, kind, null, from, to, new BigDecimal(perKg), new BigDecimal(perCbm), new BigDecimal(packing),
                new BigDecimal(labour), new BigDecimal(transport), new BigDecimal(min), null, true, null, brand);
    }

    private static PricingRuleRequest withCarrier(PricingRuleRequest r, UUID carrier) {
        return new PricingRuleRequest(r.name(), r.transferMode(), r.unitKind(), carrier, r.validFrom(), r.validTo(), r.perKg(), r.perCbm(),
                r.packingCharge(), r.labourCharge(), r.transportCharge(), r.minCharge(), r.currency(), r.active(), r.notes(), r.brandId());
    }

    /** Last known positions for the live map: Mumbai, Pune, the Arabian Sea, over Gujarat, Delhi, Chennai... */
    private static final String[][] POSITIONS = {
        {"19.2967", "73.0631"}, {"18.5204", "73.8567"}, {"19.0330", "72.8500"}, {"19.0760", "72.8777"}, {"19.1100", "72.9000"},
        {"21.5000", "65.2000"}, {"22.3000", "70.8000"}, {"28.5050", "77.2800"}, {"18.9400", "72.9600"}, {"13.0827", "80.2707"},
        {"13.0500", "80.2500"}, {"12.9767", "77.5713"}, {"15.5000", "79.5000"},
    };

    /**
     * Sign-ins for every category, all with the demo password (only when one is configured). The admin made at first
     * start is the owner. Specialists are employees of the main brand with menus of their own.
     */
    private void demoUsers(UUID companyId, UUID mainBrand, UUID express, UUID customerId, UUID agentId, UUID crewId) {
        String password = props.bootstrap().demoPassword();
        if (password == null || password.isBlank()) {
            return;
        }
        record Demo(String username, String name, Role role, UUID brandId, UUID partnerId, List<String> menus) {
        }
        List<Demo> demo = List.of(
                new Demo("manager", "Farah Siddiqui", Role.ADMIN, mainBrand, null, List.of()),
                new Demo("ops", "Priya Sharma", Role.EMPLOYEE, mainBrand, null, List.of("1000", "2000", "3000", "4001", "4002", "4003", "5000")),
                new Demo("fleet", "Ravi Verma", Role.EMPLOYEE, mainBrand, null, List.of("1000", "3000", "3006")),
                new Demo("warehouse", "Suresh Nair", Role.EMPLOYEE, mainBrand, null, List.of("1000", "2001", "4000")),
                new Demo("finance", "Neha Joshi", Role.EMPLOYEE, mainBrand, null, List.of("1000", "2001", "5000")),
                new Demo("sales", "Amit Desai", Role.EMPLOYEE, mainBrand, null, List.of("1000", "2000", "4002", "5000")),
                new Demo("employee", "Kiran Das", Role.EMPLOYEE, mainBrand, null, List.of()),
                new Demo("express", "Lakshmi Prasad", Role.ADMIN, express, null, List.of()),
                new Demo("expressops", "Vijay Kumar", Role.EMPLOYEE, express, null, List.of()),
                new Demo("customer", "Anita Rao", Role.CUSTOMER, mainBrand, customerId, List.of()),
                new Demo("agent", "Omar Haddad", Role.AGENT, mainBrand, agentId, List.of()),
                new Demo("driver", "Arjun Singh", Role.DRIVER, mainBrand, null, List.of()));
        String hash = passwordEncoder.encode(password);
        CurrentUser me = CurrentUser.get();
        for (Demo d : demo) {
            AppUser u = new AppUser();
            u.setCompanyId(companyId);
            u.setUsername(d.username());
            u.setFullName(d.name());
            u.setEmail(d.username() + "@demo.amsidel.com");
            u.setRole(d.role());
            u.setBrandId(d.brandId());
            u.setPartnerId(d.partnerId());
            u.setPasswordHash(hash);
            if (d.role() == Role.DRIVER) {
                u.setCrewId(crewId);
            }
            AppUser saved = users.save(u);
            if (!d.menus().isEmpty()) {
                menuAccess.save(me, AccessSubject.USER, saved.getId().toString(), d.menus());
            }
            if (d.role() == Role.DRIVER) {
                crewRepository.findById(crewId).ifPresent(c -> c.setUserId(saved.getId()));
            }
        }
    }
}
