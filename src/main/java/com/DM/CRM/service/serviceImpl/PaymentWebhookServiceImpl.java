package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.PaymentLink;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.PaymentLinkStatus;
import com.DM.CRM.enums.PaymentMode;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.provider.PaymentProvider;
import com.DM.CRM.repository.PaymentLinkRepository;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.PaymentRecorder;
import com.DM.CRM.service.PaymentWebhookService;
import com.DM.CRM.util.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * Step 15: Razorpay "payment_link.paid" webhook.
 * Deliberately NOT @Transactional: PaymentRecorder runs in its own transaction, so a refused payment (for example the
 * invoice was cancelled meanwhile) cannot mark anything rollback-only here. The answer is always 200 after the
 * signature passed, otherwise Razorpay would retry the same webhook for days. A booking that was refused is written
 * to the audit log so a person can check the Razorpay dashboard.
 * Safe to receive twice: the Razorpay payment id is stored as externalId and is unique.
 * Razorpay sends the amount in paise, so it is divided by 100.
 */
@Service
public class PaymentWebhookServiceImpl implements PaymentWebhookService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookServiceImpl.class);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private final PaymentProvider paymentProvider;
    private final PaymentLinkRepository paymentLinkRepository;
    private final com.DM.CRM.tenant.AgencyResolver paymentLinkResolver;
    private final com.DM.CRM.service.AgencyService agencyService;
    private final org.springframework.transaction.support.TransactionTemplate transactionTemplate;
    private final PaymentRecorder paymentRecorder;
    private final AuditService auditService;

    public PaymentWebhookServiceImpl(PaymentProvider paymentProvider,
                                     PaymentLinkRepository paymentLinkRepository,
                                     PaymentRecorder paymentRecorder,
                                     AuditService auditService,
                                     com.DM.CRM.tenant.AgencyResolver paymentLinkResolver,
                                     com.DM.CRM.service.AgencyService agencyService,
                                     org.springframework.transaction.support.TransactionTemplate transactionTemplate) {
        this.paymentProvider = paymentProvider;
        this.paymentLinkRepository = paymentLinkRepository;
        this.paymentLinkResolver = paymentLinkResolver;
        this.agencyService = agencyService;
        this.transactionTemplate = transactionTemplate;
        this.paymentRecorder = paymentRecorder;
        this.auditService = auditService;
    }

    /** Not one transaction: see MetaWebhookServiceImpl. Razorpay's payment id stays unique, so a repeat is harmless. */
    @Override
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public void receive(String rawBody, String signatureHeader) {
        if (!paymentProvider.verifyWebhookSignature(rawBody, signatureHeader)) {
            log.warn("Razorpay webhook rejected: signature does not match");
            throw new ForbiddenException("Invalid signature");
        }
        Map<?, ?> root;
        try {
            root = jsonMapper.readValue(rawBody, Map.class);
        } catch (Exception ex) {
            log.warn("Razorpay webhook ignored: body is not valid JSON");
            return;
        }
        if (!"payment_link.paid".equals(text(root.get("event")))) {
            return;
        }
        Map<?, ?> payload = asMap(root.get("payload"));
        String linkId = text(asMap(asMap(payload.get("payment_link")).get("entity")).get("id"));
        Map<?, ?> payment = asMap(asMap(payload.get("payment")).get("entity"));
        String paymentId = text(payment.get("id"));
        if (linkId == null || paymentId == null) {
            log.warn("Razorpay webhook ignored: link id or payment id is missing");
            return;
        }
        Long agencyId = paymentLinkResolver.agencyIdByPaymentLinkExternalId(linkId);
        if (agencyId == null) {
            log.warn("Razorpay payment {} is for an unknown payment link {}", paymentId, linkId);
            return;
        }
        // the agency is only known now, so the booking gets its own transaction inside that agency
        agencyService.runAs(agencyId, () ->
                transactionTemplate.executeWithoutResult(status -> book(linkId, paymentId, payment)));
    }

    private void book(String linkId, String paymentId, Map<?, ?> payment) {
        PaymentLink link = paymentLinkRepository.findByExternalId(linkId).orElse(null);
        if (link == null) {
            log.warn("Razorpay payment {} is for an unknown payment link {}", paymentId, linkId);
            return;
        }
        BigDecimal amount = payment.get("amount") instanceof Number paise
                ? new BigDecimal(paise.toString()).movePointLeft(2) : link.getAmount();
        try {
            paymentRecorder.record(link.getInvoiceId(), amount, PaymentMode.RAZORPAY, DateTimeUtil.today(),
                    paymentId, paymentId, "Razorpay payment link", true);
            link.setStatus(PaymentLinkStatus.PAID);
            link.setPaidAt(Instant.now());
            paymentLinkRepository.save(link);
        } catch (AppException ex) {
            log.warn("Razorpay payment {} could not be booked: {}", paymentId, ex.getMessage());
            auditService.record(AuditCategory.BILLING, link.getClientId(), link.getInvoiceId(),
                    "Razorpay payment " + paymentId + " of \u20B9" + amount.toPlainString()
                            + " was received but NOT booked: " + ex.getMessage()
                            + ". Check the Razorpay dashboard, then book or refund it by hand");
        }
    }

    private static Map<?, ?> asMap(Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}