package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.CategoryRequest;
import com.DM.CRM.dto.responseDto.CategoryResponse;
import com.DM.CRM.entity.Category;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ProductMapper;
import com.DM.CRM.repository.CategoryRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.ProductRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.CategoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Step 6: product categories (with parent). Rule order: role check, client access check, work, audit.
 */
@Service
@Transactional
public class CategoryServiceImpl implements CategoryService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN};
    private static final int MAX_DEPTH = 10;

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ProductMapper productMapper;
    private final AuditService auditService;

    public CategoryServiceImpl(CategoryRepository categoryRepository,
                               ProductRepository productRepository,
                               ClientRepository clientRepository,
                               CurrentUserService currentUserService,
                               ClientAccessService clientAccessService,
                               ProductMapper productMapper,
                               AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.productMapper = productMapper;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> list(Long clientId) {
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        return productMapper.toCategoryResponses(categoryRepository.findByClientIdOrderByNameAsc(clientId));
    }

    @Override
    public CategoryResponse create(Long clientId, CategoryRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        String name = request.name().trim();
        checkParent(clientId, request.parentId(), null);
        if (categoryRepository.nameExists(clientId, request.parentId(), name, null)) {
            throw new ConflictException("This category already exists");
        }

        Category category = new Category();
        category.setClientId(clientId);
        category.setParentId(request.parentId());
        category.setName(name);
        category.setStatus(EntityStatus.ACTIVE);
        Category saved = categoryRepository.save(category);

        auditService.record(AuditCategory.CLIENT, clientId, saved.getId(), "Added category " + saved.getName());
        return productMapper.toResponse(saved);
    }

    @Override
    public CategoryResponse update(Long id, CategoryRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Category category = findCategory(id);
        clientAccessService.assertCanAccess(category.getClientId());

        String name = request.name().trim();
        checkParent(category.getClientId(), request.parentId(), id);
        if (categoryRepository.nameExists(category.getClientId(), request.parentId(), name, id)) {
            throw new ConflictException("This category already exists");
        }
        category.setName(name);
        category.setParentId(request.parentId());
        Category saved = categoryRepository.save(category);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(), "Updated category " + saved.getName());
        return productMapper.toResponse(saved);
    }

    @Override
    public void delete(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Category category = findCategory(id);
        clientAccessService.assertCanAccess(category.getClientId());

        if (categoryRepository.countByParentId(id) > 0) {
            throw new ConflictException("Delete or move the sub-categories first");
        }
        if (productRepository.countByCategoryId(id) > 0) {
            throw new ConflictException("This category still has products. Move or archive them first");
        }
        categoryRepository.delete(category);

        auditService.record(AuditCategory.CLIENT, category.getClientId(), id, "Deleted category " + category.getName());
    }

    // ------------------------------------------------------------------ helpers

    /** Parent must exist, belong to the same client, and must not create a loop. */
    private void checkParent(Long clientId, Long parentId, Long selfId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new ValidationException("A category cannot be its own parent");
        }
        Long current = parentId;
        for (int depth = 0; current != null; depth++) {
            if (depth >= MAX_DEPTH) {
                throw new ValidationException("Categories can be nested up to " + MAX_DEPTH + " levels");
            }
            Category parent = categoryRepository.findById(current)
                    .orElseThrow(() -> new ValidationException("Parent category not found"));
            if (!parent.getClientId().equals(clientId)) {
                throw new ValidationException("Parent category belongs to another client");
            }
            if (selfId != null && selfId.equals(parent.getParentId())) {
                throw new ValidationException("A category cannot be moved under its own sub-category");
            }
            current = parent.getParentId();
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id).orElseThrow(() -> new NotFoundException("Category not found"));
    }
}