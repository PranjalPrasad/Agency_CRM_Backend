package com.DM.CRM.service.serviceImpl;
import com.DM.CRM.dto.requestDto.ClientContactRequest;
import com.DM.CRM.dto.requestDto.ClientListFilter;
import com.DM.CRM.dto.requestDto.ClientRequest;
import com.DM.CRM.dto.requestDto.ClientStatusRequest;
import com.DM.CRM.dto.requestDto.CommunicationDoneRequest;
import com.DM.CRM.dto.requestDto.CommunicationRequest;
import com.DM.CRM.dto.responseDto.ClientContactResponse;
import com.DM.CRM.dto.responseDto.ClientOverviewResponse;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.CommunicationResponse;
import com.DM.CRM.dto.responseDto.CommunicationSummaryResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.ClientContact;
import com.DM.CRM.entity.Communication;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CommunicationType;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ClientMapper;
import com.DM.CRM.repository.ClientContactRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CommunicationRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ClientHistoryService;
import com.DM.CRM.service.ProfileImageService;
import com.DM.CRM.service.ClientService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 5: clients, contacts and the communication timeline.
 * Rule order in every method: role check, client access check, work, audit.
 */
@Service
@Transactional
public class ClientServiceImpl implements ClientService {

    private static final Role[] STAFF = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.ACCOUNTANT};
    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    private final ClientRepository clientRepository;
    private final ClientContactRepository contactRepository;
    private final CommunicationRepository communicationRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientMapper clientMapper;
    private final AuditService auditService;
    private final ClientHistoryService historyService;
    private final ProfileImageService profileImageService;

    public ClientServiceImpl(ClientRepository clientRepository,
                             ClientContactRepository contactRepository,
                             CommunicationRepository communicationRepository,
                             UserRepository userRepository,
                             CurrentUserService currentUserService,
                             ClientAccessService clientAccessService,
                             ClientMapper clientMapper,
                             AuditService auditService,
                             ClientHistoryService historyService,
                             ProfileImageService profileImageService) {
        this.clientRepository = clientRepository;
        this.contactRepository = contactRepository;
        this.communicationRepository = communicationRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientMapper = clientMapper;
        this.auditService = auditService;
        this.historyService = historyService;
        this.profileImageService = profileImageService;
    }

    // ------------------------------------------------------------------ clients

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClientResponse> list(ClientListFilter filter) {
        // no role check: every signed-in user may list the clients they can open
        boolean all = clientAccessService.hasAllClientAccess();
        Collection<Long> ids = all ? List.of(-1L) : nonEmpty(clientAccessService.accessibleClientIds());

        int page = filter.page() == null ? 0 : Math.max(filter.page(), 0);
        int size = filter.size() == null ? 20 : Math.min(Math.max(filter.size(), 1), 100);
        Page<Client> result = clientRepository.searchList(all, ids, filter, parseStatus(filter.status()), page, size);
        return PageResponse.of(clientMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public ClientResponse get(Long id) {
        clientAccessService.assertCanAccess(id);

        return clientMapper.toResponse(findClient(id));
    }

    @Override
    public ClientResponse create(ClientRequest request, MultipartFile logo) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        String name = request.name().trim();
        checkNameFree(name, null);

        Client client = new Client();
        copyFields(client, request);
        client.setName(name);
        EntityStatus status = parseStatus(request.status());
        client.setStatus(status == null ? EntityStatus.ACTIVE : checkClientStatus(status));
        if (client.getClientSince() == null) {
            client.setClientSince(DateTimeUtil.today());
        }
        Client saved = clientRepository.save(client);
        saveLogo(saved.getId(), logo);

        historyService.record(saved.getId(), saved.getName(), "Added", "Added manually");
        auditService.record(AuditCategory.CLIENT, saved.getId(), saved.getId(), "Created client " + saved.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public ClientResponse update(Long id, ClientRequest request, MultipartFile logo) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN, Role.EXECUTIVE);
        clientAccessService.assertCanAccess(id);

        Client client = findClient(id);
        String name = request.name().trim();
        checkNameFree(name, id);
        EntityStatus status = parseStatus(request.status());
        if (status != null && status != client.getStatus()) {
            // same rule as PATCH /status: only the Agency Admin changes a status
            currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
            checkClientStatus(status);
        }

        Map<String, String> before = snapshot(client);
        copyFields(client, request);
        client.setName(name);
        if (status != null) {
            client.setStatus(status);
        }
        Client saved = clientRepository.save(client);
        saveLogo(saved.getId(), logo);

        String changes = describeChanges(before, snapshot(saved));
        if (changes.isEmpty()) {
            changes = logo != null && !logo.isEmpty() ? "Logo changed" : "Saved without changes";
        }
        historyService.record(saved.getId(), saved.getName(), "Edited", changes);
        auditService.record(AuditCategory.CLIENT, saved.getId(), saved.getId(), "Updated client " + saved.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public ClientResponse changeStatus(Long id, ClientStatusRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        clientAccessService.assertCanAccess(id);

        EntityStatus status = request.status();
        if (status != EntityStatus.ARCHIVED) {
            checkClientStatus(status);
        }
        Client client = findClient(id);
        EntityStatus old = client.getStatus();
        client.setStatus(status);
        Client saved = clientRepository.save(client);

        String reason = blankToNull(request.reason());
        historyService.record(saved.getId(), saved.getName(), "Status changed",
                "Status: " + old.getLabel() + " → " + status.getLabel());
        auditService.record(AuditCategory.CLIENT, saved.getId(), saved.getId(),
                "Client " + saved.getName() + " status " + old.getLabel() + " to " + status.getLabel()
                        + (reason == null ? "" : ". Reason: " + reason));
        return clientMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public ClientOverviewResponse overview(Long id) {
        clientAccessService.assertCanAccess(id);

        Client client = findClient(id);
        List<ClientContact> contacts = contactRepository.findByClientIdOrderByPrimaryContactDescNameAsc(id);

        // the communication timeline is the agency's internal log: client users get empty data
        CommunicationSummaryResponse summary = new CommunicationSummaryResponse(0, null, null, 0, 0, 0);
        List<CommunicationResponse> recent = List.of();
        if (currentUserService.getRole().isStaff()) {
            summary = buildSummary(id);
            recent = clientMapper.toCommunicationResponses(
                    communicationRepository.search(id, null, null, PageRequest.of(0, 5)).getContent());
        }
        // products, campaigns, creatives and leads are filled by their own modules later
        return new ClientOverviewResponse(
                clientMapper.toResponse(client),
                clientMapper.toContactResponses(contacts),
                summary,
                recent,
                List.of(), List.of(), List.of(), List.of());
    }

    // ------------------------------------------------------------------ contacts

    @Override
    @Transactional(readOnly = true)
    public List<ClientContactResponse> listContacts(Long clientId) {
        clientAccessService.assertCanAccess(clientId);

        findClient(clientId);
        return clientMapper.toContactResponses(contactRepository.findByClientIdOrderByPrimaryContactDescNameAsc(clientId));
    }

    @Override
    public ClientContactResponse addContact(Long clientId, ClientContactRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        Client client = findClient(clientId);
        boolean first = contactRepository.countByClientId(clientId) == 0;
        boolean primary = first || Boolean.TRUE.equals(request.primaryContact());
        if (primary) {
            clearPrimary(clientId, null);
        }

        ClientContact contact = new ClientContact();
        contact.setClientId(clientId);
        copyContactFields(contact, request);
        contact.setPrimaryContact(primary);
        ClientContact saved = contactRepository.save(contact);

        auditService.record(AuditCategory.CLIENT, clientId, saved.getId(),
                "Added contact " + saved.getName() + " to " + client.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public ClientContactResponse updateContact(Long contactId, ClientContactRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        ClientContact contact = findContact(contactId);
        clientAccessService.assertCanAccess(contact.getClientId());

        copyContactFields(contact, request);
        if (Boolean.TRUE.equals(request.primaryContact())) {
            clearPrimary(contact.getClientId(), contact.getId());
            contact.setPrimaryContact(true);
        }
        ClientContact saved = contactRepository.save(contact);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(), "Updated contact " + saved.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public void deleteContact(Long contactId) {
        currentUserService.assertAnyRole(CAN_EDIT);

        ClientContact contact = findContact(contactId);
        clientAccessService.assertCanAccess(contact.getClientId());

        Long clientId = contact.getClientId();
        boolean wasPrimary = contact.isPrimaryContact();
        contactRepository.delete(contact);
        if (wasPrimary) {
            // make another contact primary so the client always has one
            List<ClientContact> rest = contactRepository.findByClientIdOrderByPrimaryContactDescNameAsc(clientId);
            rest.stream().filter(c -> !c.getId().equals(contactId)).findFirst().ifPresent(next -> {
                next.setPrimaryContact(true);
                contactRepository.save(next);
            });
        }

        auditService.record(AuditCategory.CLIENT, clientId, contactId, "Deleted contact " + contact.getName());
    }

    // ------------------------------------------------------------------ communications

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CommunicationResponse> listCommunications(Long clientId, CommunicationType type, String q,
                                                                  int page, int size) {
        currentUserService.assertAnyRole(STAFF);
        clientAccessService.assertCanAccess(clientId);

        findClient(clientId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<Communication> result = communicationRepository.search(clientId, type, blankToNull(q), pageable);
        return PageResponse.of(clientMapper.toCommunicationResponses(result.getContent()), result);
    }

    @Override
    public CommunicationResponse logCommunication(Long clientId, CommunicationRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        Client client = findClient(clientId);
        Communication comm = new Communication();
        comm.setClientId(clientId);
        CommunicationType type = request.type();
        comm.setType(type);
        comm.setDirection(request.direction());
        comm.setCommDate(request.date() != null ? request.date() : DateTimeUtil.today());
        comm.setTitle(request.title().trim());
        comm.setDetail(blankToNull(request.detail()));
        // only the fields that belong to this type are kept
        comm.setVia(type.isChannel() ? null : blankToNull(request.via()));
        comm.setChangeText(type == CommunicationType.REQUIREMENT_CHANGE ? blankToNull(request.change()) : null);
        if (type == CommunicationType.COMMITMENT) {
            if (request.dueDate() != null && request.dueDate().isBefore(comm.getCommDate())) {
                throw new ValidationException("Due date cannot be before the commitment date");
            }
            comm.setDueDate(request.dueDate());
        }
        comm.setDone(false);
        comm.setLoggedByUserId(currentUserService.getUserId());
        comm.setLoggedByName(currentUserName());
        Communication saved = communicationRepository.save(comm);

        if (type == CommunicationType.REQUIREMENT_CHANGE || type == CommunicationType.APPROVAL) {
            auditService.record(AuditCategory.CLIENT, clientId, saved.getId(),
                    type.getLabel() + " logged for " + client.getName() + ": " + saved.getTitle());
        }
        return clientMapper.toResponse(saved);
    }

    @Override
    public CommunicationResponse updateCommunicationDone(Long communicationId, CommunicationDoneRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Communication comm = communicationRepository.findById(communicationId)
                .orElseThrow(() -> new NotFoundException("Communication not found"));
        clientAccessService.assertCanAccess(comm.getClientId());

        if (comm.getType() != CommunicationType.COMMITMENT) {
            throw new ValidationException("Only a commitment can be marked as done");
        }
        boolean done = request.done();
        comm.setDone(done);
        comm.setDoneAt(done ? DateTimeUtil.now() : null);
        Communication saved = communicationRepository.save(comm);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(),
                "Commitment \"" + saved.getTitle() + "\" marked " + (done ? "done" : "open"));
        return clientMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ helpers

    private CommunicationSummaryResponse buildSummary(Long clientId) {
        LocalDate today = DateTimeUtil.today();
        List<Communication> open = communicationRepository.findByClientIdAndTypeAndDoneFalse(clientId, CommunicationType.COMMITMENT);
        long overdue = open.stream().filter(c -> c.getDueDate() != null && c.getDueDate().isBefore(today)).count();
        Communication last = communicationRepository.findFirstByClientIdOrderByCommDateDescIdDesc(clientId).orElse(null);
        return new CommunicationSummaryResponse(
                communicationRepository.countByClientId(clientId),
                last == null ? null : last.getCommDate(),
                last == null ? null : last.getType().getLabel(),
                open.size(),
                overdue,
                communicationRepository.countByClientIdAndType(clientId, CommunicationType.REQUIREMENT_CHANGE));
    }

    private void clearPrimary(Long clientId, Long exceptContactId) {
        for (ClientContact other : contactRepository.findByClientId(clientId)) {
            if (other.isPrimaryContact() && !other.getId().equals(exceptContactId)) {
                other.setPrimaryContact(false);
                contactRepository.save(other);
            }
        }
    }

    private void checkManager(Long managerUserId) {
        if (managerUserId == null) {
            return;
        }
        User manager = userRepository.findById(managerUserId)
                .orElseThrow(() -> new ValidationException("Manager user not found"));
        if (!manager.getRole().isStaff()) {
            throw new ValidationException("Manager must be an agency user, not a client user");
        }
    }

    /** null = not sent, keep the saved value. "" = clear it. */
    private void copyFields(Client client, ClientRequest r) {
        client.setIndustry(merge(r.industry(), client.getIndustry()));
        client.setContactName(merge(r.contactName(), client.getContactName()));
        client.setPhone(merge(r.phone(), client.getPhone()));
        String email = merge(r.email(), client.getEmail());
        client.setEmail(email == null ? null : email.toLowerCase());
        client.setWebsite(merge(r.website(), client.getWebsite()));
        client.setGstin(merge(r.gstin(), client.getGstin()));
        client.setAddress(merge(r.address(), client.getAddress()));
        client.setCity(merge(r.city(), client.getCity()));
        client.setState(merge(r.state(), client.getState()));
        client.setServiceScope(merge(r.serviceScope(), client.getServiceScope()));
        client.setPaymentMethod(merge(r.paymentMethod(), client.getPaymentMethod()));
        client.setCountry(merge(r.country(), client.getCountry()));
        client.setCurrency(merge(r.currency(), client.getCurrency()));
        String zone = merge(r.timeZone(), client.getTimeZone());
        if (zone != null && !ZoneId.getAvailableZoneIds().contains(zone)) {
            throw new ValidationException("Time zone is not valid");
        }
        client.setTimeZone(zone);
        client.setBusinessType(merge(r.businessType(), client.getBusinessType()));
        client.setPlan(merge(r.plan(), client.getPlan()));
        client.setTaxId(merge(r.taxId(), client.getTaxId()));
        client.setPackageLink(merge(r.packageLink(), client.getPackageLink()));
        client.setStartDate(mergeDate(r.startDate(), client.getStartDate()));
        client.setEndDate(mergeDate(r.endDate(), client.getEndDate()));
        client.setClientSince(mergeDate(r.clientSince(), client.getClientSince()));
        if (client.getStartDate() != null && client.getEndDate() != null
                && client.getEndDate().isBefore(client.getStartDate())) {
            throw new ValidationException("End date must be after the start date");
        }
        if (r.managerId() != null) {
            Long managerId = r.managerId().isBlank() ? null : Long.valueOf(r.managerId());
            checkManager(managerId);
            client.setManagerUserId(managerId);
        }
    }

    private void saveLogo(Long clientId, MultipartFile logo) {
        if (logo != null && !logo.isEmpty()) {
            profileImageService.saveClientLogo(clientId, logo);
        }
    }

    private void checkNameFree(String name, Long ownId) {
        boolean taken = ownId == null ? clientRepository.existsByNameIgnoreCase(name)
                : clientRepository.existsByNameIgnoreCaseAndIdNot(name, ownId);
        if (taken) {
            throw new ConflictException("A client with this name already exists (it may be a deleted one)");
        }
    }

    /** Statuses the form and the status endpoint may set. Archiving is done by bulk delete. */
    private EntityStatus checkClientStatus(EntityStatus status) {
        if (status != EntityStatus.ACTIVE && status != EntityStatus.INACTIVE && status != EntityStatus.PAUSED
                && status != EntityStatus.COMPLETED) {
            throw new ValidationException("Client status can only be ACTIVE, PAUSED, COMPLETED or INACTIVE");
        }
        return status;
    }

    private EntityStatus parseStatus(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return EntityStatus.fromLabel(text.trim());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Unknown status: " + text);
        }
    }

    private Map<String, String> snapshot(Client c) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("Name", text(c.getName()));
        out.put("Industry", text(c.getIndustry()));
        out.put("Contact", text(c.getContactName()));
        out.put("Phone", text(c.getPhone()));
        out.put("Email", text(c.getEmail()));
        out.put("Package", text(c.getPlan()));
        out.put("Business type", text(c.getBusinessType()));
        out.put("Country", text(c.getCountry()));
        out.put("Currency", text(c.getCurrency()));
        out.put("Time zone", text(c.getTimeZone()));
        out.put("Tax ID", text(c.getTaxId()));
        out.put("GSTIN", text(c.getGstin()));
        out.put("State", text(c.getState()));
        out.put("City", text(c.getCity()));
        out.put("Package link", text(c.getPackageLink()));
        out.put("Start date", text(c.getStartDate()));
        out.put("End date", text(c.getEndDate()));
        out.put("Status", c.getStatus().getLabel());
        out.put("Manager", c.getManagerUserId() == null ? "empty"
                : userRepository.findById(c.getManagerUserId()).map(User::getFullName).orElse("empty"));
        return out;
    }

    private static String describeChanges(Map<String, String> before, Map<String, String> after) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : before.entrySet()) {
            String now = after.get(entry.getKey());
            if (!entry.getValue().equals(now)) {
                if (!out.isEmpty()) {
                    out.append("; ");
                }
                out.append(entry.getKey()).append(": ").append(entry.getValue()).append(" → ").append(now);
            }
        }
        return out.toString();
    }

    private static String text(Object value) {
        return value == null ? "empty" : value.toString();
    }

    private static String merge(String sent, String saved) {
        return sent == null ? saved : blankToNull(sent);
    }

    private static LocalDate mergeDate(String sent, LocalDate saved) {
        if (sent == null) {
            return saved;
        }
        if (sent.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(sent.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException("Date must be like 2026-12-31");
        }
    }

    private void copyContactFields(ClientContact contact, ClientContactRequest request) {
        contact.setName(request.name().trim());
        contact.setDesignation(blankToNull(request.designation()));
        contact.setPhone(blankToNull(request.phone()));
        contact.setEmail(request.email() == null || request.email().isBlank() ? null : request.email().trim().toLowerCase());
    }

    private String currentUserName() {
        return userRepository.findById(currentUserService.getUserId()).map(User::getFullName).orElse("Unknown");
    }

    private Client findClient(Long id) {
        return clientRepository.findById(id).orElseThrow(() -> new NotFoundException("Client not found"));
    }

    private ClientContact findContact(Long id) {
        return contactRepository.findById(id).orElseThrow(() -> new NotFoundException("Contact not found"));
    }

    private static Collection<Long> nonEmpty(Collection<Long> ids) {
        // an empty IN () list is not valid SQL, so use an id that never exists
        return ids.isEmpty() ? new ArrayList<>(List.of(-1L)) : ids;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}