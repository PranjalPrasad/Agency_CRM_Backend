package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.config.InvoiceProperties;
import com.DM.CRM.dto.requestDto.InvoiceCancelRequest;
import com.DM.CRM.dto.requestDto.InvoiceGenerateRequest;
import com.DM.CRM.dto.requestDto.InvoiceItemRequest;
import com.DM.CRM.dto.requestDto.InvoiceRequest;
import com.DM.CRM.dto.requestDto.InvoiceUpdateRequest;
import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.ClientPlanAddonResponse;
import com.DM.CRM.dto.responseDto.ClientPlanResponse;
import com.DM.CRM.dto.responseDto.InvoiceDetailResponse;
import com.DM.CRM.dto.responseDto.InvoicePdfResponse;
import com.DM.CRM.dto.responseDto.InvoiceResponse;
import com.DM.CRM.dto.responseDto.InvoiceStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.ClientPlan;
import com.DM.CRM.entity.Invoice;
import com.DM.CRM.entity.InvoiceItem;
import com.DM.CRM.entity.PaymentLink;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.enums.InvoiceItemKind;
import com.DM.CRM.enums.InvoiceStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.PaymentLinkStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ClientPlanMapper;
import com.DM.CRM.mapper.InvoiceMapper;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import com.DM.CRM.repository.ClientPlanRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.InvoiceItemRepository;
import com.DM.CRM.repository.InvoiceRepository;
import com.DM.CRM.repository.PaymentLinkRepository;
import com.DM.CRM.repository.PaymentRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.InvoiceNumberService;
import com.DM.CRM.service.InvoicePdfService;
import com.DM.CRM.service.InvoiceService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.GstUtil;
import com.DM.CRM.util.IndianNumberFormat;
import com.DM.CRM.util.InvoiceLineAmount;
import com.DM.CRM.util.InvoiceLineInput;
import com.DM.CRM.util.InvoiceMath;
import com.DM.CRM.util.InvoiceTotals;
import com.DM.CRM.util.MoneyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Step 15: invoices and proformas.
 * Who: Owner and Accountant write. Owner, Manager and Accountant read (staff only for the clients assigned to them).
 * A Client admin reads the invoices of their own client, but never a Draft. Other roles have no access.
 * Life of a tax invoice: Draft (editable) -> Sent -> Partially paid / Overdue -> Paid, or Cancelled. After it is sent
 * its lines never change. A proforma: Proforma (editable) -> Converted (a new Draft tax invoice is made from it).
 * Money: GST line by line, TDS on the subtotal (before GST), see InvoiceMath. The client's name, GSTIN and address
 * are copied onto the invoice, so editing the client later never changes an old invoice.
 */
@Service
@Transactional
public class InvoiceServiceImpl implements InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceServiceImpl.class);
    private static final DateTimeFormatter DATE_TEXT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private static final Role[] CAN_WRITE = {Role.AGENCY_ADMIN, Role.ACCOUNTANT};
    private static final Role[] CAN_READ = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT, Role.CLIENT_ADMIN};
    private static final Role[] CAN_SEE_STATS = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT};
    private static final List<InvoiceStatus> OPEN = List.of(InvoiceStatus.SENT, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository itemRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentLinkRepository paymentLinkRepository;
    private final ClientRepository clientRepository;
    private final ClientPlanRepository clientPlanRepository;
    private final ClientPlanMapper clientPlanMapper;
    private final InvoiceMapper invoiceMapper;
    private final InvoiceNumberService numberService;
    private final InvoicePdfService pdfService;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final EmailProvider emailProvider;
    private final AgencyProfile agency;
    private final InvoiceProperties invoiceProperties;

    public InvoiceServiceImpl(InvoiceRepository invoiceRepository,
                              InvoiceItemRepository itemRepository,
                              PaymentRepository paymentRepository,
                              PaymentLinkRepository paymentLinkRepository,
                              ClientRepository clientRepository,
                              ClientPlanRepository clientPlanRepository,
                              ClientPlanMapper clientPlanMapper,
                              InvoiceMapper invoiceMapper,
                              InvoiceNumberService numberService,
                              InvoicePdfService pdfService,
                              CurrentUserService currentUserService,
                              ClientAccessService clientAccessService,
                              ClientScopeResolver clientScopeResolver,
                              AuditService auditService,
                              NotificationService notificationService,
                              EmailProvider emailProvider,
                              AgencyProfile agency,
                              InvoiceProperties invoiceProperties) {
        this.invoiceRepository = invoiceRepository;
        this.itemRepository = itemRepository;
        this.paymentRepository = paymentRepository;
        this.paymentLinkRepository = paymentLinkRepository;
        this.clientRepository = clientRepository;
        this.clientPlanRepository = clientPlanRepository;
        this.clientPlanMapper = clientPlanMapper;
        this.invoiceMapper = invoiceMapper;
        this.numberService = numberService;
        this.pdfService = pdfService;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.emailProvider = emailProvider;
        this.agency = agency;
        this.invoiceProperties = invoiceProperties;
    }

    // ------------------------------------------------------------------ read

    @Override
    public PageResponse<InvoiceResponse> list(Long clientId, InvoiceDocType docType, InvoiceStatus status, String q,
                                              LocalDate from, LocalDate to, int page, int size) {
        currentUserService.assertAnyRole(CAN_READ);
        ClientScope scope = clientScopeResolver.resolve(clientId);

        invoiceRepository.markOverdue(DateTimeUtil.today());
        boolean hideDrafts = currentUserService.getRole().isClientRole();
        String search = q == null || q.isBlank() ? null : q.trim();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Order.desc("issueDate"), Sort.Order.desc("id")));
        Page<Invoice> result = invoiceRepository.search(scope.allClients(), scope.ids(), docType, status, hideDrafts,
                search, from, to, pageable);
        List<InvoiceResponse> content = result.getContent().stream().map(invoiceMapper::toResponse).toList();
        return PageResponse.of(content, result);
    }

    @Override
    public InvoiceStatsResponse stats(Long clientId) {
        currentUserService.assertAnyRole(CAN_SEE_STATS);
        ClientScope scope = clientScopeResolver.resolve(clientId);

        LocalDate today = DateTimeUtil.today();
        invoiceRepository.markOverdue(today);
        LocalDate monthStart = today.withDayOfMonth(1);
        LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        boolean all = scope.allClients();
        return new InvoiceStatsResponse(
                MoneyUtil.nz(invoiceRepository.sumBalance(all, scope.ids(), OPEN)),
                invoiceRepository.countByStatuses(all, scope.ids(), OPEN),
                MoneyUtil.nz(invoiceRepository.sumBalance(all, scope.ids(), List.of(InvoiceStatus.OVERDUE))),
                invoiceRepository.countByStatuses(all, scope.ids(), List.of(InvoiceStatus.OVERDUE)),
                invoiceRepository.countByStatuses(all, scope.ids(), List.of(InvoiceStatus.DRAFT)),
                MoneyUtil.nz(invoiceRepository.sumInvoiced(all, scope.ids(), monthStart, monthEnd)),
                MoneyUtil.nz(paymentRepository.sumReceived(all, scope.ids(), monthStart, monthEnd)));
    }

    @Override
    public InvoiceDetailResponse get(Long id) {
        currentUserService.assertAnyRole(CAN_READ);
        Invoice invoice = load(id);
        clientAccessService.assertCanAccess(invoice.getClientId());
        hideDraftFromClient(invoice);

        refreshOverdue(invoice);
        return invoiceMapper.toDetail(invoice);
    }

    @Override
    public InvoicePdfResponse pdf(Long id) {
        currentUserService.assertAnyRole(CAN_READ);
        Invoice invoice = load(id);
        clientAccessService.assertCanAccess(invoice.getClientId());
        hideDraftFromClient(invoice);

        refreshOverdue(invoice);
        byte[] content = pdfService.render(invoiceMapper.toDetail(invoice));
        return new InvoicePdfResponse(invoice.getNumber().replace('/', '-') + ".pdf", content);
    }

    // ------------------------------------------------------------------ create and edit

    @Override
    public InvoiceDetailResponse create(InvoiceRequest request) {
        currentUserService.assertAnyRole(CAN_WRITE);
        clientAccessService.assertCanAccess(request.clientId());

        Client client = findClient(request.clientId());
        Invoice saved = build(client, request.docType(), request.issueDate(), request.dueDate(), request.periodFrom(),
                request.periodTo(), request.tdsPercent(), request.notes(), request.items(), null);
        auditService.record(AuditCategory.BILLING, saved.getClientId(), saved.getId(), "Created "
                + saved.getDocType().getLabel().toLowerCase(Locale.ENGLISH) + " " + saved.getNumber() + " for "
                + saved.getBillToName() + ", total \u20B9" + saved.getTotal().toPlainString());
        return invoiceMapper.toDetail(saved);
    }

    @Override
    public InvoiceDetailResponse generate(InvoiceGenerateRequest request) {
        currentUserService.assertAnyRole(CAN_WRITE);
        clientAccessService.assertCanAccess(request.clientId());

        Client client = findClient(request.clientId());
        LocalDate from = request.periodFrom();
        LocalDate to = from.plusMonths(1).minusDays(1);
        if (invoiceRepository.existsByClientIdAndDocTypeAndPeriodFromAndStatusNot(client.getId(), request.docType(), from,
                InvoiceStatus.CANCELLED)) {
            throw new ConflictException("A " + request.docType().getLabel().toLowerCase(Locale.ENGLISH)
                    + " for the period starting " + from + " already exists. Cancel it first to make a new one");
        }
        ClientPlan plan = clientPlanRepository.findByClientIdOrderByStartDateDesc(client.getId()).stream()
                .filter(p -> !p.getStartDate().isAfter(from) && (p.getEndDate() == null || !p.getEndDate().isBefore(from)))
                .findFirst()
                .orElseThrow(() -> new ValidationException("This client has no plan running on " + from));
        ClientPlanResponse quote = clientPlanMapper.toResponse(plan, from);

        List<InvoiceItemRequest> items = new ArrayList<>();
        String period = DATE_TEXT.format(from) + " to " + DATE_TEXT.format(to);
        if (MoneyUtil.isPositive(quote.planPrice())) {
            String discount = quote.discountPercent() == null ? "" : " (after " + quote.discountPercent().stripTrailingZeros().toPlainString() + "% discount)";
            items.add(new InvoiceItemRequest(InvoiceItemKind.PLAN, quote.planName() + " plan, " + period + discount, null,
                    BigDecimal.ONE, quote.planPrice(), quote.planGstPercent()));
        }
        for (ClientPlanAddonResponse addon : quote.addons()) {
            items.add(new InvoiceItemRequest(InvoiceItemKind.ADDON, addon.name() + ", " + period, null,
                    BigDecimal.valueOf(addon.quantity()), addon.unitPrice(), addon.gstPercent()));
        }
        if (request.includeSetupFee()) {
            if (!MoneyUtil.isPositive(quote.setupFee())) {
                throw new ValidationException("There is no setup fee to bill (it is waived or zero)");
            }
            if (itemRepository.setupFeeAlreadyBilled(client.getId())) {
                throw new ConflictException("The setup fee was already billed to this client");
            }
            items.add(new InvoiceItemRequest(InvoiceItemKind.SETUP, "One-time setup fee, " + quote.planName() + " plan", null,
                    BigDecimal.ONE, quote.setupFee(), quote.planGstPercent()));
        }
        if (items.isEmpty()) {
            throw new ValidationException("The plan has nothing to bill for this period");
        }
        LocalDate issueDate = request.issueDate() != null ? request.issueDate() : DateTimeUtil.today();
        Invoice saved = build(client, request.docType(), issueDate, request.dueDate(), from, to, request.tdsPercent(),
                request.notes(), items, null);
        auditService.record(AuditCategory.BILLING, saved.getClientId(), saved.getId(), "Generated "
                + saved.getDocType().getLabel().toLowerCase(Locale.ENGLISH) + " " + saved.getNumber() + " from the "
                + quote.planName() + " plan for " + period + ", total \u20B9" + saved.getTotal().toPlainString());
        return invoiceMapper.toDetail(saved);
    }

    @Override
    public InvoiceDetailResponse update(Long id, InvoiceUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice invoice = load(id);
        clientAccessService.assertCanAccess(invoice.getClientId());

        boolean editable = invoice.getDocType() == InvoiceDocType.INVOICE
                ? invoice.getStatus() == InvoiceStatus.DRAFT : invoice.getStatus() == InvoiceStatus.PROFORMA;
        if (!editable) {
            throw new ConflictException("Only a draft invoice or an open proforma can be edited");
        }
        checkDates(request.issueDate(), request.dueDate(), request.periodFrom(), request.periodTo());
        Client client = findClient(invoice.getClientId());

        invoice.setIssueDate(request.issueDate());
        invoice.setDueDate(request.dueDate() != null ? request.dueDate() : request.issueDate().plusDays(invoiceProperties.dueDays()));
        invoice.setPeriodFrom(request.periodFrom());
        invoice.setPeriodTo(request.periodTo());
        invoice.setTdsPercent(request.tdsPercent() == null ? MoneyUtil.ZERO : request.tdsPercent());
        invoice.setNotes(blankToNull(request.notes()));
        snapshotClient(invoice, client);
        InvoiceTotals totals = applyTotals(invoice, request.items());
        Invoice saved = invoiceRepository.save(invoice);
        itemRepository.deleteByInvoiceId(saved.getId());
        saveItems(saved, request.items(), totals);

        auditService.record(AuditCategory.BILLING, saved.getClientId(), saved.getId(), "Edited "
                + saved.getNumber() + ", total now \u20B9" + saved.getTotal().toPlainString());
        return invoiceMapper.toDetail(saved);
    }

    // ------------------------------------------------------------------ life of the document

    @Override
    public InvoiceDetailResponse send(Long id) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice invoice = load(id);
        clientAccessService.assertCanAccess(invoice.getClientId());

        InvoiceStatus status = invoice.getStatus();
        if (status == InvoiceStatus.CANCELLED || status == InvoiceStatus.PAID || status == InvoiceStatus.CONVERTED) {
            throw new ConflictException("A " + status.getLabel().toLowerCase(Locale.ENGLISH) + " document cannot be sent");
        }
        boolean firstSend = status == InvoiceStatus.DRAFT;
        if (firstSend) {
            invoice.setStatus(InvoiceStatus.SENT);
        }
        invoice.setSentAt(Instant.now());
        Invoice saved = invoiceRepository.save(invoice);
        refreshOverdue(saved);

        boolean tax = saved.getDocType() == InvoiceDocType.INVOICE;
        String what = saved.getDocType().getLabel();
        String amountText = "\u20B9" + IndianNumberFormat.money(saved.getNetPayable());
        notificationService.notifyClient(saved.getClientId(), new NotificationRequest(NotificationType.GENERAL,
                what + " " + saved.getNumber(),
                amountText + " to pay" + (tax ? " by " + DATE_TEXT.format(saved.getDueDate()) : ""),
                saved.getId(), "invoices.html?id=" + saved.getId()));
        sendEmail(saved, what, amountText, tax);

        auditService.record(AuditCategory.BILLING, saved.getClientId(), saved.getId(),
                (firstSend ? "Sent " : "Sent again ") + saved.getNumber() + " to " + saved.getBillToName());
        return invoiceMapper.toDetail(saved);
    }

    @Override
    public InvoiceDetailResponse cancel(Long id, InvoiceCancelRequest request) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice invoice = load(id);
        clientAccessService.assertCanAccess(invoice.getClientId());

        InvoiceStatus status = invoice.getStatus();
        if (status == InvoiceStatus.CANCELLED) {
            throw new ConflictException("This document is already cancelled");
        }
        if (status == InvoiceStatus.CONVERTED) {
            throw new ConflictException("A converted proforma cannot be cancelled. Cancel the invoice made from it");
        }
        if (status == InvoiceStatus.PAID || MoneyUtil.isPositive(invoice.getPaidAmount())) {
            throw new ConflictException("Payments were received on this invoice, so it cannot be cancelled");
        }
        invoice.setStatus(InvoiceStatus.CANCELLED);
        invoice.setCancelledAt(Instant.now());
        invoice.setCancelReason(request.reason().trim());
        Invoice saved = invoiceRepository.save(invoice);
        for (PaymentLink link : paymentLinkRepository.findByInvoiceIdAndStatus(saved.getId(), PaymentLinkStatus.CREATED)) {
            link.setStatus(PaymentLinkStatus.CANCELLED);
            paymentLinkRepository.save(link);
        }
        auditService.record(AuditCategory.BILLING, saved.getClientId(), saved.getId(),
                "Cancelled " + saved.getNumber() + ". Reason: " + saved.getCancelReason());
        return invoiceMapper.toDetail(saved);
    }

    @Override
    public InvoiceDetailResponse convertProforma(Long id) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice proforma = load(id);
        clientAccessService.assertCanAccess(proforma.getClientId());

        if (proforma.getDocType() != InvoiceDocType.PROFORMA) {
            throw new ValidationException("Only a proforma can be converted");
        }
        if (proforma.getStatus() == InvoiceStatus.CONVERTED) {
            throw new ConflictException("This proforma was already converted");
        }
        if (proforma.getStatus() == InvoiceStatus.CANCELLED) {
            throw new ConflictException("A cancelled proforma cannot be converted");
        }
        Client client = findClient(proforma.getClientId());
        List<InvoiceItemRequest> items = itemRepository.findByInvoiceIdOrderBySortOrderAsc(proforma.getId()).stream()
                .map(it -> new InvoiceItemRequest(it.getKind(), it.getDescription(), it.getSacCode(), it.getQuantity(),
                        it.getUnitPrice(), it.getGstPercent()))
                .toList();
        Invoice invoice = build(client, InvoiceDocType.INVOICE, DateTimeUtil.today(), null, proforma.getPeriodFrom(),
                proforma.getPeriodTo(), proforma.getTdsPercent(), proforma.getNotes(), items, proforma.getId());

        proforma.setStatus(InvoiceStatus.CONVERTED);
        proforma.setConvertedInvoiceId(invoice.getId());
        invoiceRepository.save(proforma);
        for (PaymentLink link : paymentLinkRepository.findByInvoiceIdAndStatus(proforma.getId(), PaymentLinkStatus.CREATED)) {
            link.setStatus(PaymentLinkStatus.CANCELLED);
            paymentLinkRepository.save(link);
        }
        auditService.record(AuditCategory.BILLING, invoice.getClientId(), invoice.getId(),
                "Converted proforma " + proforma.getNumber() + " into invoice " + invoice.getNumber());
        return invoiceMapper.toDetail(invoice);
    }

    @Override
    public int markOverdue() {
        return invoiceRepository.markOverdue(DateTimeUtil.today());
    }

    // ------------------------------------------------------------------ helpers

    private Invoice load(Long id) {
        return invoiceRepository.findById(id).orElseThrow(() -> new NotFoundException("Invoice not found"));
    }

    private Client findClient(Long clientId) {
        return clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
    }

    /** A client never sees a draft: it looks like it does not exist. */
    private void hideDraftFromClient(Invoice invoice) {
        if (currentUserService.getRole().isClientRole() && invoice.getStatus() == InvoiceStatus.DRAFT) {
            throw new NotFoundException("Invoice not found");
        }
    }

    /** A sent invoice read after its due date shows Overdue even before any scheduled job has run. */
    private void refreshOverdue(Invoice invoice) {
        boolean sent = invoice.getStatus() == InvoiceStatus.SENT || invoice.getStatus() == InvoiceStatus.PARTIALLY_PAID;
        if (invoice.getDocType() == InvoiceDocType.INVOICE && sent && invoice.getDueDate().isBefore(DateTimeUtil.today())) {
            invoice.setStatus(InvoiceStatus.OVERDUE);
            invoiceRepository.save(invoice);
        }
    }

    /** Makes and saves a new document with its lines and a fresh number. */
    private Invoice build(Client client, InvoiceDocType docType, LocalDate issueDate, LocalDate dueDate,
                          LocalDate periodFrom, LocalDate periodTo, BigDecimal tdsPercent, String notes,
                          List<InvoiceItemRequest> items, Long convertedFromId) {
        checkDates(issueDate, dueDate, periodFrom, periodTo);
        Invoice invoice = new Invoice();
        invoice.setClientId(client.getId());
        invoice.setDocType(docType);
        invoice.setStatus(docType == InvoiceDocType.INVOICE ? InvoiceStatus.DRAFT : InvoiceStatus.PROFORMA);
        invoice.setIssueDate(issueDate);
        invoice.setDueDate(dueDate != null ? dueDate : issueDate.plusDays(invoiceProperties.dueDays()));
        invoice.setPeriodFrom(periodFrom);
        invoice.setPeriodTo(periodTo);
        invoice.setTdsPercent(tdsPercent == null ? MoneyUtil.ZERO : tdsPercent);
        invoice.setNotes(blankToNull(notes));
        invoice.setPaidAmount(MoneyUtil.ZERO);
        invoice.setConvertedFromId(convertedFromId);
        snapshotClient(invoice, client);
        InvoiceTotals totals = applyTotals(invoice, items);
        invoice.setNumber(numberService.next(docType, issueDate));
        Invoice saved = invoiceRepository.save(invoice);
        saveItems(saved, items, totals);
        return saved;
    }

    private void checkDates(LocalDate issueDate, LocalDate dueDate, LocalDate periodFrom, LocalDate periodTo) {
        if (dueDate != null && dueDate.isBefore(issueDate)) {
            throw new ValidationException("The due date cannot be before the issue date");
        }
        if ((periodFrom == null) != (periodTo == null)) {
            throw new ValidationException("Give both period dates or none");
        }
        if (periodFrom != null && periodTo.isBefore(periodFrom)) {
            throw new ValidationException("The period end cannot be before the period start");
        }
    }

    /** Copies the client's details onto the invoice. */
    private void snapshotClient(Invoice invoice, Client client) {
        invoice.setBillToName(client.getName());
        invoice.setBillToGstin(client.getGstin() == null || client.getGstin().isBlank() ? null : client.getGstin().trim().toUpperCase(Locale.ENGLISH));
        StringBuilder address = new StringBuilder();
        for (String part : new String[]{client.getAddress(), client.getCity()}) {
            if (part != null && !part.isBlank()) {
                if (address.length() > 0) {
                    address.append(", ");
                }
                address.append(part.trim());
            }
        }
        String text = address.toString();
        invoice.setBillToAddress(text.isEmpty() ? null : text.length() > 255 ? text.substring(0, 255) : text);
        invoice.setBillToState(blankToNull(client.getState()));
        invoice.setBillToEmail(blankToNull(client.getEmail()));
        invoice.setBillToPhone(blankToNull(client.getPhone()));
    }

    /** Works out all amounts and puts them on the invoice. Refuses an invoice with nothing to pay. */
    private InvoiceTotals applyTotals(Invoice invoice, List<InvoiceItemRequest> items) {
        List<InvoiceLineInput> inputs = new ArrayList<>();
        for (InvoiceItemRequest item : items) {
            inputs.add(new InvoiceLineInput(item.quantity(), item.unitPrice(), item.gstPercent()));
        }
        boolean intra = GstUtil.isIntraState(agency.gstin(), agency.state(), invoice.getBillToGstin(), invoice.getBillToState());
        InvoiceTotals totals = InvoiceMath.calculate(inputs, invoice.getTdsPercent(), intra);
        if (!MoneyUtil.isPositive(totals.netPayable())) {
            throw new ValidationException("The amount to be paid must be more than 0");
        }
        invoice.setSubtotal(totals.subtotal());
        invoice.setGstAmount(totals.gst());
        invoice.setCgstAmount(totals.cgst());
        invoice.setSgstAmount(totals.sgst());
        invoice.setIgstAmount(totals.igst());
        invoice.setTotal(totals.total());
        invoice.setTdsAmount(totals.tdsAmount());
        invoice.setNetPayable(totals.netPayable());
        return totals;
    }

    private void saveItems(Invoice invoice, List<InvoiceItemRequest> items, InvoiceTotals totals) {
        for (int index = 0; index < items.size(); index++) {
            InvoiceItemRequest request = items.get(index);
            InvoiceLineAmount amount = totals.lines().get(index);
            InvoiceItem item = new InvoiceItem();
            item.setClientId(invoice.getClientId());
            item.setInvoiceId(invoice.getId());
            item.setSortOrder(index + 1);
            item.setKind(request.kind() == null ? InvoiceItemKind.CUSTOM : request.kind());
            item.setDescription(request.description().trim());
            item.setSacCode(request.sacCode() == null || request.sacCode().isBlank() ? invoiceProperties.sacCode() : request.sacCode().trim());
            item.setQuantity(request.quantity());
            item.setUnitPrice(MoneyUtil.round(request.unitPrice()));
            item.setGstPercent(request.gstPercent());
            item.setLineTotal(amount.lineTotal());
            item.setGstAmount(amount.gstAmount());
            itemRepository.save(item);
        }
    }

    /** The email must never undo the send: a failure is logged and the invoice stays Sent. */
    private void sendEmail(Invoice invoice, String what, String amountText, boolean tax) {
        if (invoice.getBillToEmail() == null) {
            return;
        }
        try {
            String html = "<p>Dear " + HtmlUtils.htmlEscape(invoice.getBillToName()) + ",</p>"
                    + "<p>Your " + HtmlUtils.htmlEscape(what.toLowerCase(Locale.ENGLISH)) + " <b>"
                    + HtmlUtils.htmlEscape(invoice.getNumber()) + "</b> for " + HtmlUtils.htmlEscape(amountText)
                    + (tax ? " is due on " + DATE_TEXT.format(invoice.getDueDate()) : " is ready") + ".</p>"
                    + "<p>You can view and download it in the client portal.</p>"
                    + "<p>Regards,<br>" + HtmlUtils.htmlEscape(agency.name()) + "</p>";
            emailProvider.send(new EmailMessage(invoice.getBillToEmail(), what + " " + invoice.getNumber(), html));
        } catch (RuntimeException ex) {
            log.warn("Email for {} could not be sent: {}", invoice.getNumber(), ex.getMessage());
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}