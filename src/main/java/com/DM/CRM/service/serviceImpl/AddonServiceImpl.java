package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.AddonRequest;
import com.DM.CRM.dto.responseDto.AddonResponse;
import com.DM.CRM.entity.Addon;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.mapper.PlanMapper;
import com.DM.CRM.repository.AddonRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AddonService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Step 14: add-ons. Only the Owner changes them. Owner, Manager and Accountant can read them.
 * A new add-on price is used for plan quotes at once and for invoices made after the change.
 * Invoices that exist keep their own copy of the price (Step 15).
 */
@Service
@Transactional
public class AddonServiceImpl implements AddonService {

    private static final Role[] CAN_READ = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT};
    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN};

    private final AddonRepository addonRepository;
    private final PlanMapper planMapper;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public AddonServiceImpl(AddonRepository addonRepository,
                            PlanMapper planMapper,
                            CurrentUserService currentUserService,
                            AuditService auditService) {
        this.addonRepository = addonRepository;
        this.planMapper = planMapper;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AddonResponse> list(boolean includeInactive) {
        currentUserService.assertAnyRole(CAN_READ);

        return planMapper.toAddonResponses(includeInactive
                ? addonRepository.findAllByOrderByNameAsc() : addonRepository.findByActiveTrueOrderByNameAsc());
    }

    @Override
    public AddonResponse create(AddonRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        String name = request.name().trim();
        if (addonRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("An add-on with this name already exists");
        }
        Addon addon = new Addon();
        apply(addon, request, name);
        addon.setActive(request.active() == null || request.active());
        Addon saved = addonRepository.save(addon);

        auditService.record(AuditCategory.BILLING, null, saved.getId(), "Created add-on " + saved.getName()
                + ": " + saved.getPrice() + " " + saved.getBillingType().getLabel().toLowerCase() + ", GST " + saved.getGstPercent() + "%");
        return planMapper.toAddonResponse(saved);
    }

    @Override
    public AddonResponse update(Long id, AddonRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Addon addon = addonRepository.findById(id).orElseThrow(() -> new NotFoundException("Add-on not found"));
        String name = request.name().trim();
        if (addonRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("An add-on with this name already exists");
        }
        String old = addon.getPrice() + " " + addon.getBillingType().getLabel().toLowerCase();
        apply(addon, request, name);
        if (request.active() != null) {
            addon.setActive(request.active());
        }
        Addon saved = addonRepository.save(addon);

        auditService.record(AuditCategory.BILLING, null, saved.getId(), "Updated add-on " + saved.getName()
                + " (was " + old + ", now " + saved.getPrice() + " " + saved.getBillingType().getLabel().toLowerCase()
                + (saved.isActive() ? ")" : ", inactive)"));
        return planMapper.toAddonResponse(saved);
    }

    private void apply(Addon addon, AddonRequest request, String name) {
        addon.setName(name);
        addon.setDescription(request.description() == null || request.description().isBlank() ? null : request.description().trim());
        addon.setPrice(MoneyUtil.round(request.price()));
        addon.setBillingType(request.billingType());
        addon.setGstPercent(request.gstPercent());
    }
}