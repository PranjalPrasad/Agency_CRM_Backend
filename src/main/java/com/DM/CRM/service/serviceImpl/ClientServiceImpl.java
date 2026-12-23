package com.DM.CRM.service.serviceImpl;
import com.DM.CRM.dto.requestDto.ClientContactRequest;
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
import com.DM.CRM.service.ClientService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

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

    public ClientServiceImpl(ClientRepository clientRepository,
                             ClientContactRepository contactRepository,
                             CommunicationRepository communicationRepository,
                             UserRepository userRepository,
                             CurrentUserService currentUserService,
                             ClientAccessService clientAccessService,
                             ClientMapper clientMapper,
                             AuditService auditService) {
        this.clientRepository = clientRepository;
        this.contactRepository = contactRepository;
        this.communicationRepository = communicationRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientMapper = clientMapper;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------ clients

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClientResponse> list(String q, EntityStatus status, Long managerUserId, int page, int size) {
        // no role check: every signed-in user may list the clients they can open
        boolean all = clientAccessService.hasAllClientAccess();
        Collection<Long> ids = all ? List.of(-1L) : nonEmpty(clientAccessService.accessibleClientIds());

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("name").ascending());
        String search = blankToNull(q);
        Page<Client> result = clientRepository.search(all, ids, search, status, managerUserId, pageable);
        return PageResponse.of(clientMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public ClientResponse get(Long id) {
        clientAccessService.assertCanAccess(id);

        return clientMapper.toResponse(findClient(id));
    }

    @Override
    public ClientResponse create(ClientRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        String name = request.name().trim();
        if (clientRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A client with this name already exists");
        }
        checkManager(request.managerUserId());

        Client client = new Client();
        copyFields(client, request);
        client.setName(name);
        client.setStatus(EntityStatus.ACTIVE);
        if (client.getClientSince() == null) {
            client.setClientSince(DateTimeUtil.today());
        }
        Client saved = clientRepository.save(client);

        auditService.record(AuditCategory.CLIENT, saved.getId(), saved.getId(), "Created client " + saved.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public ClientResponse update(Long id, ClientRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN, Role.EXECUTIVE);
        clientAccessService.assertCanAccess(id);

        Client client = findClient(id);
        String name = request.name().trim();
        if (clientRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("A client with this name already exists");
        }
        checkManager(request.managerUserId());

        copyFields(client, request);
        client.setName(name);
        Client saved = clientRepository.save(client);

        auditService.record(AuditCategory.CLIENT, saved.getId(), saved.getId(), "Updated client " + saved.getName());
        return clientMapper.toResponse(saved);
    }

    @Override
    public ClientResponse changeStatus(Long id, ClientStatusRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        clientAccessService.assertCanAccess(id);

        EntityStatus status = request.status();
        if (status != EntityStatus.ACTIVE && status != EntityStatus.INACTIVE && status != EntityStatus.ARCHIVED) {
            throw new ValidationException("Client status can only be ACTIVE, INACTIVE or ARCHIVED");
        }
        Client client = findClient(id);
        EntityStatus old = client.getStatus();
        client.setStatus(status);
        Client saved = clientRepository.save(client);

        String reason = blankToNull(request.reason());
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

    private void copyFields(Client client, ClientRequest request) {
        client.setIndustry(blankToNull(request.industry()));
        client.setContactName(blankToNull(request.contactName()));
        client.setPhone(blankToNull(request.phone()));
        client.setEmail(request.email() == null || request.email().isBlank() ? null : request.email().trim().toLowerCase());
        client.setWebsite(blankToNull(request.website()));
        client.setGstin(blankToNull(request.gstin()));
        client.setAddress(blankToNull(request.address()));
        client.setCity(blankToNull(request.city()));
        client.setState(blankToNull(request.state()));
        client.setServiceScope(blankToNull(request.serviceScope()));
        client.setPaymentMethod(blankToNull(request.paymentMethod()));
        client.setManagerUserId(request.managerUserId());
        if (request.clientSince() != null) {
            client.setClientSince(request.clientSince());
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