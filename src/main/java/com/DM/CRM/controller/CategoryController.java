package com.DM.CRM.controller;
import com.DM.CRM.dto.requestDto.CategoryRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.CategoryResponse;
import com.DM.CRM.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Step 6 endpoints: categories. Controller only validates and calls one service method.
 */
@RestController
@RequestMapping("/api")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/clients/{clientId}/categories")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<CategoryResponse>> list(@PathVariable Long clientId) {
        return ApiResponse.success(categoryService.list(clientId));
    }

    @PostMapping("/clients/{clientId}/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CategoryResponse> create(@PathVariable Long clientId, @Valid @RequestBody CategoryRequest request) {
        return ApiResponse.success(categoryService.create(clientId, request), "Category created");
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CategoryResponse> update(@PathVariable Long id, @Valid @RequestBody CategoryRequest request) {
        return ApiResponse.success(categoryService.update(id, request), "Category updated");
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return ApiResponse.success(null, "Category deleted");
    }
}