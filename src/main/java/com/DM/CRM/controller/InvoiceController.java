package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.InvoiceCancelRequest;
import com.DM.CRM.dto.requestDto.InvoiceGenerateRequest;
import com.DM.CRM.dto.requestDto.InvoiceRequest;
import com.DM.CRM.dto.requestDto.InvoiceUpdateRequest;
import com.DM.CRM.dto.requestDto.PaymentRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.InvoiceDetailResponse;
import com.DM.CRM.dto.responseDto.InvoicePdfResponse;
import com.DM.CRM.dto.responseDto.InvoiceResponse;
import com.DM.CRM.dto.responseDto.InvoiceStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.PaymentLinkResponse;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.enums.InvoiceStatus;
import com.DM.CRM.service.InvoiceService;
import com.DM.CRM.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * Step 15 endpoints: invoices, proformas, payments, payment links and PDF.
 * Controller only validates and calls one service method. All rules live in the services.
 * Fixed paths (stats, generate) are matched before /{id}.
 */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;
    private final PaymentService paymentService;

    public InvoiceController(InvoiceService invoiceService, PaymentService paymentService) {
        this.invoiceService = invoiceService;
        this.paymentService = paymentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT','CLIENT_ADMIN')")
    public ApiResponse<PageResponse<InvoiceResponse>> list(@RequestParam(required = false) Long clientId,
                                                           @RequestParam(required = false) InvoiceDocType docType,
                                                           @RequestParam(required = false) InvoiceStatus status,
                                                           @RequestParam(required = false) String q,
                                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(invoiceService.list(clientId, docType, status, q, from, to, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT')")
    public ApiResponse<InvoiceStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(invoiceService.stats(clientId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> create(@Valid @RequestBody InvoiceRequest request) {
        return ApiResponse.success(invoiceService.create(request), "Invoice created");
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> generate(@Valid @RequestBody InvoiceGenerateRequest request) {
        return ApiResponse.success(invoiceService.generate(request), "Invoice created from the client plan");
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT','CLIENT_ADMIN')")
    public ApiResponse<InvoiceDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(invoiceService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> update(@PathVariable Long id, @Valid @RequestBody InvoiceUpdateRequest request) {
        return ApiResponse.success(invoiceService.update(id, request), "Invoice saved");
    }

    @PostMapping("/{id}/send")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> send(@PathVariable Long id) {
        return ApiResponse.success(invoiceService.send(id), "Sent to the client");
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> cancel(@PathVariable Long id, @Valid @RequestBody InvoiceCancelRequest request) {
        return ApiResponse.success(invoiceService.cancel(id, request), "Cancelled");
    }

    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> recordPayment(@PathVariable Long id, @Valid @RequestBody PaymentRequest request) {
        return ApiResponse.success(paymentService.recordPayment(id, request), "Payment recorded");
    }

    @PostMapping("/{id}/payment-link")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<PaymentLinkResponse> paymentLink(@PathVariable Long id) {
        return ApiResponse.success(paymentService.createLink(id), "Payment link ready");
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT','CLIENT_ADMIN')")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        InvoicePdfResponse file = invoiceService.pdf(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }
}