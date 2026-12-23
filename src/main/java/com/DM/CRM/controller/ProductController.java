package com.DM.CRM.controller;
import com.DM.CRM.util.PageRequestFactory;
import com.DM.CRM.dto.requestDto.PriceChangeRequest;
import com.DM.CRM.dto.requestDto.ProductRequest;
import com.DM.CRM.dto.requestDto.ProductStatusRequest;
import com.DM.CRM.dto.requestDto.ProductUpdateRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.ProductPriceHistoryResponse;
import com.DM.CRM.dto.responseDto.ProductResponse;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.ProductType;
import com.DM.CRM.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Step 6 endpoints: products, price change, price history.
 * Controller only validates and calls one service method. All rules live in ProductService.
 */
@RestController
@RequestMapping("/api")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/clients/{clientId}/products")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<ProductResponse>> list(@PathVariable Long clientId,
                                                           @RequestParam(required = false) String q,
                                                           @RequestParam(required = false) Long categoryId,
                                                           @RequestParam(required = false) ProductType type,
                                                           @RequestParam(required = false) EntityStatus status,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(productService.list(clientId, q, categoryId, type, status, page, size));
    }

    @PostMapping("/clients/{clientId}/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<ProductResponse> create(@PathVariable Long clientId, @Valid @RequestBody ProductRequest request) {
        return ApiResponse.success(productService.create(clientId, request), "Product created");
    }

    @GetMapping("/products/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ProductResponse> get(@PathVariable Long id) {
        return ApiResponse.success(productService.get(id));
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<ProductResponse> update(@PathVariable Long id, @Valid @RequestBody ProductUpdateRequest request) {
        return ApiResponse.success(productService.update(id, request), "Product updated");
    }

    @PutMapping("/products/{id}/price")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<ProductResponse> changePrice(@PathVariable Long id, @Valid @RequestBody PriceChangeRequest request) {
        return ApiResponse.success(productService.changePrice(id, request), "Price changed");
    }

    @PatchMapping("/products/{id}/status")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<ProductResponse> changeStatus(@PathVariable Long id, @Valid @RequestBody ProductStatusRequest request) {
        return ApiResponse.success(productService.changeStatus(id, request), "Product status changed");
    }

    @PatchMapping("/products/{id}/archive")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<ProductResponse> archive(@PathVariable Long id) {
        return ApiResponse.success(productService.archive(id), "Product archived");
    }

    @GetMapping("/products/{id}/price-history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<ProductPriceHistoryResponse>> priceHistory(@PathVariable Long id,
                                                                               @RequestParam(defaultValue = "0") int page,
                                                                               @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(PageRequestFactory.slice(productService.priceHistory(id), page, size));
    }
}