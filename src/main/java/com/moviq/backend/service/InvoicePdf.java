/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.dto.FinanceDtos.Carried;
import com.moviq.backend.dto.FinanceDtos.InvoiceDetail;
import com.moviq.backend.dto.FinanceDtos.InvoiceLine;
import com.moviq.backend.entity.Brand;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * An invoice as a PDF (OpenPDF, as in Company Portal): the brand and its GSTIN, the customer billed and the supplier,
 * the booking and its tracking ID, what was carried, the charges with tax and discount, the total, what is paid and
 * still due, and the brand's bank details for paying. DejaVu Sans (resources/fonts, free licence) has the rupee sign.
 */
@Component
public class InvoicePdf {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final Color INK = new Color(0x14, 0x11, 0x2e);
    private static final Color MUTED = new Color(0x64, 0x61, 0x8a);
    private static final Color ACCENT = new Color(0x4f, 0x46, 0xe5);
    private static final Color LINE = new Color(0xe7, 0xe4, 0xf5);
    private static final Color WASH = new Color(0xf6, 0xf4, 0xff);

    private final BaseFont regular;
    private final BaseFont bold;

    public InvoicePdf() {
        this.regular = font("fonts/DejaVuSans.ttf");
        this.bold = font("fonts/DejaVuSans-Bold.ttf");
    }

    public byte[] render(InvoiceDetail inv, Brand brand) {
        return render(inv, brand, null);
    }

    /** With the brand's logo (PNG or JPEG) at the top left, when it has one. */
    public byte[] render(InvoiceDetail inv, Brand brand, byte[] logo) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 40, 40, 40, 48);
        try {
            PdfWriter.getInstance(doc, out);
            doc.addTitle("Invoice " + inv.invoiceNumber());
            doc.addAuthor(brand.getName());
            doc.addCreator("Moviq · IANEL Technologies");
            doc.open();
            header(doc, inv, brand, logo);
            parties(doc, inv);
            carried(doc, inv);
            charges(doc, inv);
            payNote(doc, inv, brand);
            doc.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("The invoice PDF could not be made", e);
        }
        return out.toByteArray();
    }

    private void header(Document doc, InvoiceDetail inv, Brand brand, byte[] logo) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[] {60, 40});
        t.setWidthPercentage(100);
        PdfPCell left = cell(null);
        Image img = logo(logo);
        if (img != null) {
            left.addElement(img);
        }
        left.addElement(new Paragraph(brand.getName(), f(bold, img != null ? 12 : 16, INK)));
        StringBuilder sb = new StringBuilder();
        if (brand.getAddress() != null) {
            sb.append(brand.getAddress()).append('\n');
        }
        if (brand.getGstNumber() != null) {
            sb.append("GSTIN ").append(brand.getGstNumber()).append('\n');
        }
        String contact = String.join("  ·  ", java.util.stream.Stream.of(brand.getContactNumber(), brand.getEmail(), brand.getWebsite())
                .filter(java.util.Objects::nonNull).toList());
        if (!contact.isEmpty()) {
            sb.append(contact);
        }
        left.addElement(new Paragraph(sb.toString().trim(), f(regular, 8.5f, MUTED)));
        t.addCell(left);

        PdfPCell right = cell(null);
        right.setHorizontalAlignment(Element.ALIGN_RIGHT);
        Paragraph title = new Paragraph(inv.status().name().equals("CANCELLED") ? "INVOICE (CANCELLED)" : "TAX INVOICE", f(bold, 15, ACCENT));
        title.setAlignment(Element.ALIGN_RIGHT);
        right.addElement(title);
        Paragraph meta = new Paragraph();
        meta.setAlignment(Element.ALIGN_RIGHT);
        meta.add(new Chunk(inv.invoiceNumber() + (inv.revision() > 1 ? "  (revision " + inv.revision() + ")" : "") + "\n", f(bold, 10, INK)));
        if (inv.externalNumber() != null) {
            meta.add(new Chunk("Their number " + inv.externalNumber() + "\n", f(regular, 8.5f, MUTED)));
        }
        meta.add(new Chunk("Date " + DAY.format(inv.invoiceDate()) + "   ·   Due " + DAY.format(inv.dueDate()) + "\n", f(regular, 9, INK)));
        meta.add(new Chunk("Booking " + inv.bookingNumber() + "   ·   Tracking " + inv.trackId(), f(regular, 8.5f, MUTED)));
        right.addElement(meta);
        t.addCell(right);
        doc.add(t);
        doc.add(rule());
    }

    /** The logo fitted into 160 × 52 points (wide logos keep their width, tall ones their height); none if it cannot be read. */
    private static Image logo(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            Image img = Image.getInstance(bytes);
            img.scaleToFit(160, 52);
            img.setAlignment(Element.ALIGN_LEFT);
            img.setSpacingAfter(6);
            return img;
        } catch (Exception e) {
            return null;
        }
    }

    private void parties(Document doc, InvoiceDetail inv) throws DocumentException {
        PdfPTable t = new PdfPTable(new float[] {50, 50});
        t.setWidthPercentage(100);
        t.setSpacingBefore(6);
        PdfPCell bill = boxed();
        bill.addElement(new Paragraph("BILL TO", f(bold, 7.5f, MUTED)));
        bill.addElement(new Paragraph(inv.customerName(), f(bold, 10.5f, INK)));
        if (inv.customerAddress() != null) {
            bill.addElement(new Paragraph(inv.customerAddress(), f(regular, 8.5f, INK)));
        }
        if (inv.customerTaxId() != null) {
            bill.addElement(new Paragraph("GSTIN / Tax ID " + inv.customerTaxId(), f(regular, 8.5f, MUTED)));
        }
        t.addCell(bill);
        PdfPCell sup = boxed();
        sup.addElement(new Paragraph("SUPPLIER", f(bold, 7.5f, MUTED)));
        sup.addElement(new Paragraph(inv.supplierName() == null ? "—" : inv.supplierName(), f(bold, 10.5f, INK)));
        if (inv.supplierAddress() != null) {
            sup.addElement(new Paragraph(inv.supplierAddress(), f(regular, 8.5f, INK)));
        }
        t.addCell(sup);
        doc.add(t);
    }

    private void carried(Document doc, InvoiceDetail inv) throws DocumentException {
        if (inv.carried().isEmpty()) {
            return;
        }
        doc.add(section("Packages and bundles carried"));
        PdfPTable t = new PdfPTable(new float[] {12, 26, 34, 10, 9, 9});
        t.setWidthPercentage(100);
        for (String h : new String[] {"Type", "ID", "Description", "Packages", "Kg", "m³"}) {
            t.addCell(head(h));
        }
        for (Carried c : inv.carried()) {
            t.addCell(body(c.type()));
            t.addCell(body(c.code()));
            t.addCell(body(c.description() == null ? "—" : c.description()));
            t.addCell(num(String.valueOf(c.packageCount())));
            t.addCell(num(plain(c.weightKg())));
            t.addCell(num(plain(c.volumeCbm())));
        }
        doc.add(t);
    }

    private void charges(Document doc, InvoiceDetail inv) throws DocumentException {
        doc.add(section("Charges"));
        PdfPTable t = new PdfPTable(new float[] {70, 30});
        t.setWidthPercentage(100);
        t.addCell(head("Description"));
        PdfPCell amountHead = head("Amount (" + inv.currency() + ")");
        amountHead.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(amountHead);
        for (InvoiceLine l : inv.lines()) {
            t.addCell(body(l.description()));
            t.addCell(num(money(l.amount(), inv.currency())));
        }
        doc.add(t);

        PdfPTable s = new PdfPTable(new float[] {70, 30});
        s.setWidthPercentage(100);
        total(s, "Subtotal", money(inv.subtotal(), inv.currency()), false);
        total(s, "Tax / VAT (" + plain(inv.taxRate()) + "%)", money(inv.taxAmount(), inv.currency()), false);
        total(s, "Total invoice amount", money(inv.total(), inv.currency()), true);
        if (inv.amountPaid().signum() > 0) {
            total(s, "Paid", money(inv.amountPaid(), inv.currency()), false);
            total(s, "Balance due", money(inv.due(), inv.currency()), true);
        }
        doc.add(s);
        Paragraph words = new Paragraph("Amount in words: " + words(inv.total(), inv.currency()), f(regular, 8, MUTED));
        words.setSpacingBefore(4);
        doc.add(words);
    }

    private void payNote(Document doc, InvoiceDetail inv, Brand brand) throws DocumentException {
        doc.add(section("How to pay"));
        StringBuilder sb = new StringBuilder();
        if (brand.getBankName() != null || brand.getAccountNumber() != null) {
            sb.append("Bank transfer: ").append(brand.getBankName() == null ? "" : brand.getBankName());
            if (brand.getAccountName() != null) {
                sb.append(" · ").append(brand.getAccountName());
            }
            if (brand.getAccountNumber() != null) {
                sb.append(" · A/c ").append(brand.getAccountNumber());
            }
            if (brand.getIfsc() != null) {
                sb.append(" · IFSC ").append(brand.getIfsc());
            }
            sb.append('\n');
        }
        if (brand.getUpiId() != null) {
            sb.append("UPI: ").append(brand.getUpiId()).append('\n');
        }
        sb.append("Online: card or UPI through the customer portal (Razorpay). Please quote ").append(inv.invoiceNumber())
                .append(" with your payment.");
        doc.add(new Paragraph(sb.toString(), f(regular, 8.5f, INK)));
        if (inv.notes() != null) {
            Paragraph n = new Paragraph("Notes: " + inv.notes(), f(regular, 8.5f, MUTED));
            n.setSpacingBefore(6);
            doc.add(n);
        }
        Paragraph foot = new Paragraph("This is a computer-generated invoice. " + brand.getName() + " · issued through Moviq.", f(regular, 7.5f, MUTED));
        foot.setSpacingBefore(14);
        foot.setAlignment(Element.ALIGN_CENTER);
        doc.add(foot);
    }

    // ------------------------------------------------------------------ pieces

    private Paragraph section(String title) {
        Paragraph p = new Paragraph(title.toUpperCase(Locale.ENGLISH), f(bold, 8, ACCENT));
        p.setSpacingBefore(12);
        p.setSpacingAfter(4);
        return p;
    }

    private Paragraph rule() {
        Paragraph p = new Paragraph(" ");
        p.setSpacingAfter(2);
        return p;
    }

    private PdfPCell cell(Phrase p) {
        PdfPCell c = p == null ? new PdfPCell() : new PdfPCell(p);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(0);
        return c;
    }

    private PdfPCell boxed() {
        PdfPCell c = new PdfPCell();
        c.setBorderColor(LINE);
        c.setBackgroundColor(WASH);
        c.setPadding(8);
        return c;
    }

    private PdfPCell head(String s) {
        PdfPCell c = new PdfPCell(new Phrase(s, f(bold, 8, MUTED)));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINE);
        c.setPaddingBottom(5);
        return c;
    }

    private PdfPCell body(String s) {
        PdfPCell c = new PdfPCell(new Phrase(s, f(regular, 8.5f, INK)));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderColor(LINE);
        c.setPaddingTop(4);
        c.setPaddingBottom(5);
        return c;
    }

    private PdfPCell num(String s) {
        PdfPCell c = body(s);
        c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return c;
    }

    private void total(PdfPTable t, String label, String value, boolean strong) {
        PdfPCell l = new PdfPCell(new Phrase(label, f(strong ? bold : regular, strong ? 10 : 9, INK)));
        l.setBorder(Rectangle.NO_BORDER);
        l.setHorizontalAlignment(Element.ALIGN_RIGHT);
        l.setPaddingTop(4);
        PdfPCell v = new PdfPCell(new Phrase(value, f(strong ? bold : regular, strong ? 10 : 9, strong ? ACCENT : INK)));
        v.setBorder(Rectangle.NO_BORDER);
        v.setHorizontalAlignment(Element.ALIGN_RIGHT);
        v.setPaddingTop(4);
        t.addCell(l);
        t.addCell(v);
    }

    private Font f(BaseFont base, float size, Color color) {
        return new Font(base, size, Font.NORMAL, color);
    }

    /** 1,23,456.00 for INR (lakh grouping), 123,456.00 otherwise; the rupee sign for INR. */
    static String money(BigDecimal v, String currency) {
        BigDecimal a = (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
        if (!"INR".equals(currency)) {
            return new DecimalFormat("#,##0.00").format(a) + " " + currency;
        }
        String s = a.abs().toPlainString();
        String whole = s.substring(0, s.indexOf('.'));
        String paise = s.substring(s.indexOf('.'));
        StringBuilder g = new StringBuilder();
        if (whole.length() > 3) {
            String head = whole.substring(0, whole.length() - 3);
            String last = whole.substring(whole.length() - 3);
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) {
                    g.append(',');
                }
                g.append(head.charAt(i));
            }
            g.append(',').append(last);
        } else {
            g.append(whole);
        }
        return (a.signum() < 0 ? "-₹" : "₹") + g + paise;
    }

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve",
        "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    /**
     * The amount in words, as invoices state it: "Rupees Eight Thousand Four Hundred Thirty Seven and Fifty Paise Only" for
     * INR (lakh and crore), "Eight Thousand ... AED and 50/100 Only" for other currencies (thousand and million).
     */
    static String words(BigDecimal v, String currency) {
        BigDecimal a = (v == null ? BigDecimal.ZERO : v).abs().setScale(2, RoundingMode.HALF_UP);
        long whole = a.longValue();
        int cents = a.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        boolean inr = "INR".equals(currency);
        String w = whole == 0 ? "Zero" : inr ? indian(whole) : international(whole);
        if (inr) {
            return "Rupees " + w + (cents > 0 ? " and " + below100(cents) + " Paise" : "") + " Only";
        }
        return w + " " + currency + (cents > 0 ? " and " + cents + "/100" : "") + " Only";
    }

    private static String indian(long n) {
        StringBuilder sb = new StringBuilder();
        long crore = n / 10_000_000;
        n %= 10_000_000;
        if (crore > 0) {
            sb.append(crore >= 100 ? indian(crore) : below100((int) crore)).append(" Crore ");
        }
        long lakh = n / 100_000;
        n %= 100_000;
        if (lakh > 0) {
            sb.append(below100((int) lakh)).append(" Lakh ");
        }
        long thousand = n / 1000;
        n %= 1000;
        if (thousand > 0) {
            sb.append(below100((int) thousand)).append(" Thousand ");
        }
        sb.append(below1000((int) n));
        return sb.toString().trim().replaceAll(" +", " ");
    }

    private static String international(long n) {
        String[] units = {"", " Thousand", " Million", " Billion"};
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (n > 0) {
            int part = (int) (n % 1000);
            if (part > 0) {
                sb.insert(0, below1000(part) + units[i] + " ");
            }
            n /= 1000;
            i++;
        }
        return sb.toString().trim().replaceAll(" +", " ");
    }

    private static String below1000(int n) {
        String hundreds = n >= 100 ? ONES[n / 100] + " Hundred" : "";
        String rest = below100(n % 100);
        return (hundreds + " " + rest).trim();
    }

    private static String below100(int n) {
        return n < 20 ? ONES[n] : (TENS[n / 10] + " " + ONES[n % 10]).trim();
    }

    private static String plain(BigDecimal b) {
        return b == null ? "0" : b.stripTrailingZeros().toPlainString();
    }

    private static BaseFont font(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            byte[] bytes = in.readAllBytes();
            return BaseFont.createFont(path.substring(path.lastIndexOf('/') + 1), BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
        } catch (IOException e) {
            throw new UncheckedIOException("The invoice font " + path + " is missing", e);
        }
    }
}
