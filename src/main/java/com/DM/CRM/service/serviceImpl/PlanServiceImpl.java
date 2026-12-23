package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.PlanPriceRequest;
import com.DM.CRM.dto.requestDto.PlanRequest;
import com.DM.CRM.dto.requestDto.PlanUpdateRequest;
import com.DM.CRM.dto.responseDto.PlanPriceResponse;
import com.DM.CRM.dto.responseDto.PlanResponse;
import com.DM.CRM.entity.Plan;
import com.DM.CRM.entity.PlanPrice;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.PlanMapper;
import com.DM.CRM.mapper.PlanPriceResolver;
import com.DM.CRM.repository.PlanPriceRepository;
import com.DM.CRM.repository.PlanRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.PlanService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 14: agency plans. Only the Owner changes plans and prices. Owner, Manager and Accountant can read them.
 * Prices are never overwritten: every change is a new plan_prices row with a start date. A change must start
 * after today, so invoices that already exist never change. A newer scheduled change replaces an older scheduled one.
 */
@Service
@Transactional
public class PlanServiceImpl implements PlanService {

    private static final Role[] CAN_READ = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT};
    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN};
    private static final int MAX_FEATURE_TEXT = 1000;

    private final PlanRepository planRepository;
    private final PlanPriceRepository priceRepository;
    private final PlanPriceResolver priceResolver;
    private final PlanMapper planMapper;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public PlanServiceImpl(PlanRepository planRepository,
                           PlanPriceRepository priceRepository,
                           PlanPriceResolver priceResolver,
                           PlanMapper planMapper,
                           CurrentUserService currentUserService,
                           AuditService auditService) {
        this.planRepository = planRepository;
        this.priceRepository = priceRepository;
        this.priceResolver = priceResolver;
        this.planMapper = planMapper;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlanResponse> list(boolean includeInactive) {
        currentUserService.assertAnyRole(CAN_READ);

        List<Plan> plans = includeInactive
                ? planRepository.findAllByOrderBySortOrderAscIdAsc()
                : planRepository.findByActiveTrueOrderBySortOrderAscIdAsc();
        return planMapper.toResponses(plans);
    }

    @Override
    @Transactional(readOnly = true)
    public PlanResponse get(Long id) {
        currentUserService.assertAnyRole(CAN_READ);

        return planMapper.toResponse(findPlan(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PlanPriceResponse> priceHistory(Long id) {
        currentUserService.assertAnyRole(CAN_READ);

        findPlan(id);
        List<PlanPriceResponse> result = new ArrayList<>();
        for (PlanPrice price : priceRepository.findByPlanIdOrderByEffectiveFromDesc(id)) {
            result.add(planMapper.toPriceResponse(price));
        }
        return result;
    }

    @Override
    public PlanResponse create(PlanRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        String name = request.name().trim();
        if (planRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A plan with this name already exists");
        }
        Plan plan = new Plan();
        plan.setName(name);
        plan.setDescription(blankToNull(request.description()));
        plan.setFeatures(featureText(request.features()));
        plan.setActive(true);
        plan.setSortOrder((int) planRepository.count() + 1);
        Plan saved = planRepository.save(plan);

        PlanPrice price = new PlanPrice();
        price.setPlanId(saved.getId());
        price.setMonthlyPrice(MoneyUtil.round(request.monthlyPrice()));
        price.setSetupFee(MoneyUtil.round(request.setupFee()));
        price.setGstPercent(request.gstPercent());
        price.setEffectiveFrom(DateTimeUtil.today());
        priceRepository.save(price);

        auditService.record(AuditCategory.BILLING, null, saved.getId(), "Created plan " + saved.getName()
                + ": monthly " + price.getMonthlyPrice() + ", setup " + price.getSetupFee() + ", GST " + price.getGstPercent() + "%");
        return planMapper.toResponse(saved);
    }

    @Override
    public PlanResponse update(Long id, PlanUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Plan plan = findPlan(id);
        String name = request.name().trim();
        if (planRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("A plan with this name already exists");
        }
        plan.setName(name);
        plan.setDescription(blankToNull(request.description()));
        plan.setFeatures(featureText(request.features()));
        plan.setActive(request.active());
        if (request.sortOrder() != null) {
            plan.setSortOrder(request.sortOrder());
        }
        Plan saved = planRepository.save(plan);

        String change = "";
        if (request.price() != null) {
            change = schedulePrice(saved, request.price());
        }
        auditService.record(AuditCategory.BILLING, null, saved.getId(), "Updated plan " + saved.getName()
                + (saved.isActive() ? "" : " (inactive)") + change);
        return planMapper.toResponse(saved);
    }

    /** Saves a new price row that starts on a future date. Returns the text for the audit line. */
    private String schedulePrice(Plan plan, PlanPriceRequest request) {
        LocalDate today = DateTimeUtil.today();
        if (!request.effectiveFrom().isAfter(today)) {
            throw new ValidationException("A price change must start on a future date, so existing invoices never change");
        }
        PlanPrice current = priceResolver.priceAt(plan.getId(), today);
        boolean same = current.getMonthlyPrice().compareTo(request.monthlyPrice()) == 0
                && current.getSetupFee().compareTo(request.setupFee()) == 0
                && current.getGstPercent().compareTo(request.gstPercent()) == 0;
        if (same) {
            throw new ValidationException("The new price is the same as the current price");
        }
        priceRepository.deleteAll(priceRepository.findByPlanIdAndEffectiveFromGreaterThan(plan.getId(), today));
        priceRepository.flush();

        PlanPrice price = new PlanPrice();
        price.setPlanId(plan.getId());
        price.setMonthlyPrice(MoneyUtil.round(request.monthlyPrice()));
        price.setSetupFee(MoneyUtil.round(request.setupFee()));
        price.setGstPercent(request.gstPercent());
        price.setEffectiveFrom(request.effectiveFrom());
        priceRepository.save(price);
        return ". Price change from " + request.effectiveFrom() + ": monthly " + current.getMonthlyPrice()
                + " to " + price.getMonthlyPrice() + ", setup " + current.getSetupFee() + " to " + price.getSetupFee()
                + ", GST " + current.getGstPercent() + "% to " + price.getGstPercent() + "%";
    }

    private String featureText(List<String> features) {
        String text = PlanMapper.joinFeatures(features);
        if (text != null && text.length() > MAX_FEATURE_TEXT) {
            throw new ValidationException("The feature list is too long (max " + MAX_FEATURE_TEXT + " characters)");
        }
        return text;
    }

    private Plan findPlan(Long id) {
        return planRepository.findById(id).orElseThrow(() -> new NotFoundException("Plan not found"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}