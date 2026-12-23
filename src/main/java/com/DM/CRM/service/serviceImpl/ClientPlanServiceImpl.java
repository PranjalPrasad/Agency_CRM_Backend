package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ClientPlanAddonRequest;
import com.DM.CRM.dto.requestDto.ClientPlanRequest;
import com.DM.CRM.dto.responseDto.ClientPlanOverviewResponse;
import com.DM.CRM.entity.Addon;
import com.DM.CRM.entity.ClientPlan;
import com.DM.CRM.entity.ClientPlanAddon;
import com.DM.CRM.entity.Plan;
import com.DM.CRM.enums.AddonBillingType;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ClientPlanMapper;
import com.DM.CRM.repository.AddonRepository;
import com.DM.CRM.repository.ClientPlanAddonRepository;
import com.DM.CRM.repository.ClientPlanRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.PlanRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ClientPlanService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 14: the plan of a client. Owner and Manager (assigned to the client) assign it. Owner, Manager and
 * Accountant read it. Client users never see the agency's pricing.
 * History: a change closes the old period (end date = day before) and opens a new one, so nothing is overwritten.
 * Rules: the first plan can start on any date. A later change must start today or after, and after the current
 * plan started, so periods that were already invoiced never change. Planning a change again replaces the
 * earlier planned one. Correcting a plan that started today replaces it in place.
 */
@Service
@Transactional
public class ClientPlanServiceImpl implements ClientPlanService {

    private static final Role[] CAN_READ = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT};
    private static final Role[] CAN_ASSIGN = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    private final ClientPlanRepository clientPlanRepository;
    private final ClientPlanAddonRepository clientPlanAddonRepository;
    private final PlanRepository planRepository;
    private final AddonRepository addonRepository;
    private final ClientRepository clientRepository;
    private final ClientPlanMapper clientPlanMapper;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final AuditService auditService;

    public ClientPlanServiceImpl(ClientPlanRepository clientPlanRepository,
                                 ClientPlanAddonRepository clientPlanAddonRepository,
                                 PlanRepository planRepository,
                                 AddonRepository addonRepository,
                                 ClientRepository clientRepository,
                                 ClientPlanMapper clientPlanMapper,
                                 CurrentUserService currentUserService,
                                 ClientAccessService clientAccessService,
                                 AuditService auditService) {
        this.clientPlanRepository = clientPlanRepository;
        this.clientPlanAddonRepository = clientPlanAddonRepository;
        this.planRepository = planRepository;
        this.addonRepository = addonRepository;
        this.clientRepository = clientRepository;
        this.clientPlanMapper = clientPlanMapper;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public ClientPlanOverviewResponse get(Long clientId) {
        currentUserService.assertAnyRole(CAN_READ);
        clientAccessService.assertCanAccess(clientId);

        return overview(clientId);
    }

    @Override
    public ClientPlanOverviewResponse assign(Long clientId, ClientPlanRequest request) {
        currentUserService.assertAnyRole(CAN_ASSIGN);
        clientAccessService.assertCanAccess(clientId);

        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        Plan plan = planRepository.findById(request.planId()).orElseThrow(() -> new ValidationException("Plan not found"));
        if (!plan.isActive()) {
            throw new ValidationException("The plan " + plan.getName() + " is not active and cannot be given to a client");
        }
        if (request.customMonthlyPrice() != null && request.discountPercent() != null) {
            throw new ValidationException("Use a custom price or a discount, not both");
        }
        Map<Long, Integer> addonQuantities = checkAddons(request.addons());

        LocalDate today = DateTimeUtil.today();
        LocalDate start = request.startDate();
        List<ClientPlan> rows = clientPlanRepository.findByClientIdOrderByStartDateDesc(clientId);
        ClientPlan started = null;
        for (ClientPlan row : rows) {
            if (!row.getStartDate().isAfter(today)) {
                started = row;
                break;
            }
        }
        boolean sameDayFix = started != null && start.equals(today) && start.equals(started.getStartDate());
        if (started != null && !sameDayFix) {
            if (start.isBefore(today)) {
                throw new ValidationException("A plan change must start today or later. Old invoices are never changed");
            }
            if (!start.isAfter(started.getStartDate())) {
                throw new ValidationException("The new plan must start after the current plan, which started on "
                        + started.getStartDate());
            }
        }
        // a change that was planned earlier is replaced by this one
        for (ClientPlan row : rows) {
            if (row.getStartDate().isAfter(today)) {
                clientPlanAddonRepository.deleteByClientPlanId(row.getId());
                clientPlanRepository.delete(row);
            }
        }
        ClientPlan target;
        if (sameDayFix) {
            target = started;
            clientPlanAddonRepository.deleteByClientPlanId(target.getId());
        } else {
            target = new ClientPlan();
            target.setClientId(clientId);
            if (started != null && (started.getEndDate() == null || started.getEndDate().isAfter(start.minusDays(1)))) {
                started.setEndDate(start.minusDays(1));
                clientPlanRepository.save(started);
            }
        }
        target.setPlanId(plan.getId());
        target.setCustomMonthlyPrice(request.customMonthlyPrice() == null ? null : MoneyUtil.round(request.customMonthlyPrice()));
        target.setDiscountPercent(request.discountPercent());
        target.setWaiveSetupFee(request.waiveSetupFee());
        target.setStartDate(start);
        target.setEndDate(null);
        target.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        ClientPlan saved = clientPlanRepository.save(target);

        for (Map.Entry<Long, Integer> entry : addonQuantities.entrySet()) {
            ClientPlanAddon link = new ClientPlanAddon();
            link.setClientId(clientId);
            link.setClientPlanId(saved.getId());
            link.setAddonId(entry.getKey());
            link.setQuantity(entry.getValue());
            clientPlanAddonRepository.save(link);
        }
        auditService.record(AuditCategory.BILLING, clientId, saved.getId(), (sameDayFix ? "Corrected" : "Set")
                + " plan " + plan.getName() + " from " + start
                + (saved.getCustomMonthlyPrice() != null ? ", custom monthly price " + saved.getCustomMonthlyPrice() : "")
                + (saved.getDiscountPercent() != null ? ", discount " + saved.getDiscountPercent() + "%" : "")
                + (saved.isWaiveSetupFee() ? ", setup fee waived" : "")
                + ", " + addonQuantities.size() + " monthly add-ons");
        return overview(clientId);
    }

    private ClientPlanOverviewResponse overview(Long clientId) {
        LocalDate today = DateTimeUtil.today();
        ClientPlan current = null;
        ClientPlan upcoming = null;
        for (ClientPlan row : clientPlanRepository.findByClientIdOrderByStartDateDesc(clientId)) {
            if (row.getStartDate().isAfter(today)) {
                upcoming = row;
            } else if (current == null && (row.getEndDate() == null || !row.getEndDate().isBefore(today))) {
                current = row;
            }
        }
        return new ClientPlanOverviewResponse(
                current == null ? null : clientPlanMapper.toResponse(current, today),
                upcoming == null ? null : clientPlanMapper.toResponse(upcoming, upcoming.getStartDate()));
    }

    /** Every add-on must exist, be active and be monthly. Returns addonId to quantity, in the order given. */
    private Map<Long, Integer> checkAddons(List<ClientPlanAddonRequest> items) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        if (items == null) {
            return result;
        }
        for (ClientPlanAddonRequest item : items) {
            if (result.containsKey(item.addonId())) {
                throw new ValidationException("An add-on is listed twice");
            }
            Addon addon = addonRepository.findById(item.addonId())
                    .orElseThrow(() -> new ValidationException("Add-on " + item.addonId() + " was not found"));
            if (!addon.isActive()) {
                throw new ValidationException("The add-on " + addon.getName() + " is not active");
            }
            if (addon.getBillingType() != AddonBillingType.MONTHLY) {
                throw new ValidationException(addon.getName() + " is a one-time add-on. Put it on an invoice instead");
            }
            result.put(item.addonId(), item.quantity());
        }
        return result;
    }
}