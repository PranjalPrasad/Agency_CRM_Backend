package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.PaymentRequest;
import com.DM.CRM.dto.responseDto.InvoiceDetailResponse;
import com.DM.CRM.dto.responseDto.PaymentLinkResponse;
import com.DM.CRM.entity.Invoice;
import com.DM.CRM.entity.PaymentLink;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.enums.InvoiceStatus;
import com.DM.CRM.enums.PaymentLinkStatus;
import com.DM.CRM.enums.PaymentMode;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.InvoiceMapper;
import com.DM.CRM.provider.PaymentProvider;
import com.DM.CRM.provider.dto.PaymentLinkResult;
import com.DM.CRM.repository.InvoiceRepository;
import com.DM.CRM.repository.PaymentLinkRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.PaymentRecorder;
import com.DM.CRM.service.PaymentService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.InvoiceMath;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Step 15: recording payments and making payment links. Owner and Accountant only.
 * Booking the money is done by PaymentRecorder (shared with the Razorpay webhook).
 * A payment link is made for the balance. If an open link for the same balance exists it is returned again,
 * otherwise old open links are cancelled and a new one is made, so a client can never pay a stale amount.
 */
@Service
@Transactional
public class PaymentServiceImpl implements PaymentService {

    private static final Role[] CAN_WRITE = {Role.AGENCY_ADMIN, Role.ACCOUNTANT};
    private static final List<InvoiceStatus> PAYABLE = List.of(InvoiceStatus.SENT, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);

    private final InvoiceRepository invoiceRepository;
    private final PaymentLinkRepository paymentLinkRepository;
    private final PaymentRecorder paymentRecorder;
    private final PaymentProvider paymentProvider;
    private final InvoiceMapper invoiceMapper;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final AuditService auditService;

    public PaymentServiceImpl(InvoiceRepository invoiceRepository,
                              PaymentLinkRepository paymentLinkRepository,
                              PaymentRecorder paymentRecorder,
                              PaymentProvider paymentProvider,
                              InvoiceMapper invoiceMapper,
                              CurrentUserService currentUserService,
                              ClientAccessService clientAccessService,
                              AuditService auditService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentLinkRepository = paymentLinkRepository;
        this.paymentRecorder = paymentRecorder;
        this.paymentProvider = paymentProvider;
        this.invoiceMapper = invoiceMapper;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.auditService = auditService;
    }

    @Override
    public InvoiceDetailResponse recordPayment(Long invoiceId, PaymentRequest request) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice invoice = load(invoiceId);
        clientAccessService.assertCanAccess(invoice.getClientId());

        if (request.mode() == PaymentMode.RAZORPAY) {
            throw new ValidationException("Razorpay payments are booked automatically. Choose another payment mode");
        }
        paymentRecorder.record(invoiceId, request.amount(), request.mode(), request.paidOn(), request.reference(),
                null, request.notes(), false);
        return invoiceMapper.toDetail(load(invoiceId));
    }

    @Override
    public PaymentLinkResponse createLink(Long invoiceId) {
        currentUserService.assertAnyRole(CAN_WRITE);
        Invoice invoice = load(invoiceId);
        clientAccessService.assertCanAccess(invoice.getClientId());

        if (invoice.getDocType() != InvoiceDocType.INVOICE) {
            throw new ValidationException("A payment link can only be made for a tax invoice");
        }
        if (!PAYABLE.contains(invoice.getStatus())) {
            throw new ConflictException("A payment link needs a sent invoice with a balance. This one is "
                    + invoice.getStatus().getLabel().toLowerCase(Locale.ENGLISH));
        }
        boolean notYetMarked = invoice.getStatus() == InvoiceStatus.SENT || invoice.getStatus() == InvoiceStatus.PARTIALLY_PAID;
        if (notYetMarked && invoice.getDueDate().isBefore(DateTimeUtil.today())) {
            invoice.setStatus(InvoiceStatus.OVERDUE);
            invoiceRepository.save(invoice);
        }
        BigDecimal balance = InvoiceMath.balance(invoice.getNetPayable(), invoice.getPaidAmount());
        if (!MoneyUtil.isPositive(balance)) {
            throw new ConflictException("There is no balance left to pay");
        }
        Optional<PaymentLink> open = paymentLinkRepository.findFirstByInvoiceIdAndStatusOrderByIdDesc(invoiceId, PaymentLinkStatus.CREATED);
        if (open.isPresent() && open.get().getAmount().compareTo(balance) == 0) {
            return invoiceMapper.toLink(open.get());
        }
        for (PaymentLink old : paymentLinkRepository.findByInvoiceIdAndStatus(invoiceId, PaymentLinkStatus.CREATED)) {
            old.setStatus(PaymentLinkStatus.CANCELLED);
            paymentLinkRepository.save(old);
        }
        PaymentLinkResult result = paymentProvider.createLink(invoice.getNumber(), balance, invoice.getBillToName(),
                invoice.getBillToPhone());

        PaymentLink link = new PaymentLink();
        link.setClientId(invoice.getClientId());
        link.setInvoiceId(invoice.getId());
        link.setExternalId(result.externalId());
        link.setUrl(result.url());
        link.setAmount(MoneyUtil.round(result.amount()));
        link.setStatus(PaymentLinkStatus.CREATED);
        PaymentLink saved = paymentLinkRepository.save(link);

        auditService.record(AuditCategory.BILLING, invoice.getClientId(), invoice.getId(),
                "Payment link for \u20B9" + saved.getAmount().toPlainString() + " created for " + invoice.getNumber());
        return invoiceMapper.toLink(saved);
    }

    private Invoice load(Long id) {
        return invoiceRepository.findById(id).orElseThrow(() -> new NotFoundException("Invoice not found"));
    }
}