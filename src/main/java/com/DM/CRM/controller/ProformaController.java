package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.InvoiceDetailResponse;
import com.DM.CRM.service.InvoiceService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Step 15: turns a proforma into a tax invoice. Proformas are created and read through /api/invoices. */
@RestController
@RequestMapping("/api/proformas")
public class ProformaController {

    private final InvoiceService invoiceService;

    public ProformaController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping("/{id}/convert")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','ACCOUNTANT')")
    public ApiResponse<InvoiceDetailResponse> convert(@PathVariable Long id) {
        return ApiResponse.success(invoiceService.convertProforma(id), "Converted to a tax invoice");
    }
}