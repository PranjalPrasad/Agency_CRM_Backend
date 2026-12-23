package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.config.InvoiceProperties;
import com.DM.CRM.dto.responseDto.InvoiceDetailResponse;
import com.DM.CRM.dto.responseDto.InvoiceItemResponse;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.enums.InvoiceStatus;
import com.DM.CRM.util.IndianNumberFormat;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.DM.CRM.service.InvoicePdfService;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Step 15: invoice PDF with OpenPDF. A4, agency block, bill-to block, lines, GST split, TDS, amount in words,
 * bank and UPI details, terms. The standard PDF fonts have no rupee sign, so amounts are written with "Rs.".
 * Amounts use Indian digit grouping (12,34,567.00).
 */
@Service
public class InvoicePdfServiceImpl implements InvoicePdfService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final Color HEADER_BACKGROUND = new Color(235, 238, 243);
    private static final Color LINE = new Color(200, 205, 212);
    private static final Color MUTED = new Color(95, 105, 120);

    private final AgencyProfile agency;
    private final InvoiceProperties invoiceProperties;

    public InvoicePdfServiceImpl(AgencyProfile agency, InvoiceProperties invoiceProperties) {
        this.agency = agency;
        this.invoiceProperties = invoiceProperties;
    }

    @Override
    public byte[] render(InvoiceDetailResponse inv) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(headerBlock(inv));
            document.add(space(8));
            document.add(billToBlock(inv));
            document.add(space(10));
            document.add(itemsTable(inv));
            document.add(space(6));
            document.add(totalsTable(inv));
            document.add(space(8));
            document.add(new Paragraph("Invoice total in words: " + inv.amountInWords(), font(false, 9)));
            document.add(space(10));
            addPaymentDetails(document);
            if (inv.notes() != null && !inv.notes().isBlank()) {
                document.add(new Paragraph("Notes: " + inv.notes(), font(false, 9)));
                document.add(space(4));
            }
            document.add(new Paragraph("Terms: " + invoiceProperties.terms(), font(false, 8, MUTED)));
            document.add(space(6));
            String footer = inv.docType() == InvoiceDocType.PROFORMA
                    ? "This is a proforma invoice. It is not a tax invoice and cannot be used to claim input tax credit."
                    : "This is a computer generated invoice and does not need a signature.";
            document.add(new Paragraph(footer, font(false, 8, MUTED)));
            document.close();
        } catch (DocumentException ex) {
            throw new IllegalStateException("The PDF could not be created", ex);
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ blocks

    private PdfPTable headerBlock(InvoiceDetailResponse inv) {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);

        List<String> left = new ArrayList<>();
        addIfPresent(left, agency.address());
        addIfPresent(left, agency.gstin() == null || agency.gstin().isBlank() ? null : "GSTIN: " + agency.gstin());
        addIfPresent(left, join(" | ", agency.email(), agency.phone()));
        PdfPCell agencyCell = blockCell(false);
        Paragraph agencyText = new Paragraph();
        agencyText.add(new Phrase(agency.name() + "\n", font(true, 16)));
        agencyText.add(new Phrase(String.join("\n", left), font(false, 9, MUTED)));
        agencyCell.addElement(agencyText);
        table.addCell(agencyCell);

        String title = inv.docType() == InvoiceDocType.PROFORMA ? "PROFORMA INVOICE" : "TAX INVOICE";
        List<String> right = new ArrayList<>();
        right.add("No: " + inv.number());
        right.add("Date: " + DATE.format(inv.issueDate()));
        if (inv.docType() == InvoiceDocType.INVOICE) {
            right.add("Due date: " + DATE.format(inv.dueDate()));
        }
        if (inv.periodFrom() != null && inv.periodTo() != null) {
            right.add("Period: " + DATE.format(inv.periodFrom()) + " to " + DATE.format(inv.periodTo()));
        }
        if (inv.status() == InvoiceStatus.PAID || inv.status() == InvoiceStatus.CANCELLED) {
            right.add("Status: " + inv.status().getLabel().toUpperCase(Locale.ENGLISH));
        }
        PdfPCell titleCell = blockCell(false);
        Paragraph titleText = new Paragraph();
        titleText.setAlignment(Element.ALIGN_RIGHT);
        titleText.add(new Phrase(title + "\n", font(true, 16)));
        titleText.add(new Phrase(String.join("\n", right), font(false, 9)));
        titleCell.addElement(titleText);
        table.addCell(titleCell);
        return table;
    }

    private PdfPTable billToBlock(InvoiceDetailResponse inv) {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);
        List<String> lines = new ArrayList<>();
        addIfPresent(lines, inv.billToAddress());
        addIfPresent(lines, inv.billToState());
        addIfPresent(lines, inv.billToGstin() == null ? null : "GSTIN: " + inv.billToGstin());
        addIfPresent(lines, join(" | ", inv.billToEmail(), inv.billToPhone()));
        PdfPCell cell = blockCell(true);
        Paragraph text = new Paragraph();
        text.add(new Phrase("Bill to\n", font(true, 8, MUTED)));
        text.add(new Phrase(inv.clientName() + "\n", font(true, 11)));
        text.add(new Phrase(String.join("\n", lines), font(false, 9)));
        cell.addElement(text);
        table.addCell(cell);
        return table;
    }

    private PdfPTable itemsTable(InvoiceDetailResponse inv) throws DocumentException {
        PdfPTable table = new PdfPTable(8);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{5, 33, 9, 7, 13, 13, 7, 13});
        table.setHeaderRows(1);
        String[] heads = {"#", "Description", "SAC", "Qty", "Rate (Rs.)", "Taxable (Rs.)", "GST %", "GST (Rs.)"};
        for (int i = 0; i < heads.length; i++) {
            PdfPCell head = cell(heads[i], font(true, 8), i == 1 ? Element.ALIGN_LEFT : Element.ALIGN_CENTER, true);
            head.setBackgroundColor(HEADER_BACKGROUND);
            table.addCell(head);
        }
        for (InvoiceItemResponse item : inv.items()) {
            table.addCell(cell(String.valueOf(item.sortOrder()), font(false, 8), Element.ALIGN_CENTER, true));
            table.addCell(cell(item.description(), font(false, 8), Element.ALIGN_LEFT, true));
            table.addCell(cell(item.sacCode() == null ? "" : item.sacCode(), font(false, 8), Element.ALIGN_CENTER, true));
            table.addCell(cell(plain(item.quantity()), font(false, 8), Element.ALIGN_RIGHT, true));
            table.addCell(cell(IndianNumberFormat.money(item.unitPrice()), font(false, 8), Element.ALIGN_RIGHT, true));
            table.addCell(cell(IndianNumberFormat.money(item.lineTotal()), font(false, 8), Element.ALIGN_RIGHT, true));
            table.addCell(cell(plain(item.gstPercent()), font(false, 8), Element.ALIGN_RIGHT, true));
            table.addCell(cell(IndianNumberFormat.money(item.gstAmount()), font(false, 8), Element.ALIGN_RIGHT, true));
        }
        return table;
    }

    private PdfPTable totalsTable(InvoiceDetailResponse inv) throws DocumentException {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(48);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setWidths(new float[]{60, 40});
        addTotal(table, "Subtotal", inv.subtotal(), false);
        if (inv.igstAmount().signum() > 0) {
            addTotal(table, "IGST", inv.igstAmount(), false);
        } else {
            addTotal(table, "CGST", inv.cgstAmount(), false);
            addTotal(table, "SGST", inv.sgstAmount(), false);
        }
        addTotal(table, "Invoice total", inv.total(), true);
        if (inv.tdsAmount().signum() > 0) {
            addTotal(table, "Less TDS " + plain(inv.tdsPercent()) + "% (on subtotal)", inv.tdsAmount().negate(), false);
            addTotal(table, "Net payable", inv.netPayable(), true);
        }
        if (inv.docType() == InvoiceDocType.INVOICE && inv.paidAmount().signum() > 0) {
            addTotal(table, "Received", inv.paidAmount().negate(), false);
            addTotal(table, "Balance due", inv.balanceAmount(), true);
        }
        return table;
    }

    private void addPaymentDetails(Document document) throws DocumentException {
        List<String> lines = new ArrayList<>();
        addIfPresent(lines, agency.bankName() == null || agency.bankName().isBlank() ? null : "Bank: " + agency.bankName());
        addIfPresent(lines, agency.accountName() == null || agency.accountName().isBlank() ? null : "Account name: " + agency.accountName());
        addIfPresent(lines, agency.accountNumber() == null || agency.accountNumber().isBlank() ? null : "Account number: " + agency.accountNumber());
        addIfPresent(lines, agency.ifsc() == null || agency.ifsc().isBlank() ? null : "IFSC: " + agency.ifsc());
        addIfPresent(lines, agency.upiId() == null || agency.upiId().isBlank() ? null : "UPI: " + agency.upiId());
        if (lines.isEmpty()) {
            return;
        }
        document.add(new Paragraph("Payment details", font(true, 9)));
        document.add(new Paragraph(String.join("\n", lines), font(false, 9)));
        document.add(space(8));
    }

    // ------------------------------------------------------------------ small helpers

    private void addTotal(PdfPTable table, String label, BigDecimal amount, boolean bold) {
        PdfPCell name = cell(label, font(bold, 9), Element.ALIGN_LEFT, true);
        PdfPCell value = cell(IndianNumberFormat.money(amount), font(bold, 9), Element.ALIGN_RIGHT, true);
        if (bold) {
            name.setBackgroundColor(HEADER_BACKGROUND);
            value.setBackgroundColor(HEADER_BACKGROUND);
        }
        table.addCell(name);
        table.addCell(value);
    }

    private static PdfPCell cell(String text, Font font, int align, boolean border) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setHorizontalAlignment(align);
        cell.setPadding(4f);
        cell.setBorderColor(LINE);
        if (!border) {
            cell.setBorder(Rectangle.NO_BORDER);
        }
        return cell;
    }

    /** An empty cell that gets a Paragraph with addElement (several fonts in one cell). */
    private static PdfPCell blockCell(boolean border) {
        PdfPCell cell = new PdfPCell();
        cell.setPadding(4f);
        cell.setBorderColor(LINE);
        if (!border) {
            cell.setBorder(Rectangle.NO_BORDER);
        }
        return cell;
    }

    private static Font font(boolean bold, float size) {
        return FontFactory.getFont(bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, size, Color.BLACK);
    }

    private static Font font(boolean bold, float size, Color color) {
        return FontFactory.getFont(bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, size, color);
    }

    private static Paragraph space(float height) {
        Paragraph paragraph = new Paragraph(" ", font(false, height));
        paragraph.setLeading(height);
        return paragraph;
    }

    private static void addIfPresent(List<String> lines, String value) {
        if (value != null && !value.isBlank()) {
            lines.add(value);
        }
    }

    private static String join(String separator, String first, String second) {
        boolean hasFirst = first != null && !first.isBlank();
        boolean hasSecond = second != null && !second.isBlank();
        if (hasFirst && hasSecond) {
            return first + separator + second;
        }
        return hasFirst ? first : hasSecond ? second : null;
    }

    /** 1.00 becomes 1 and 18.00 becomes 18, 2.50 stays 2.5. */
    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}