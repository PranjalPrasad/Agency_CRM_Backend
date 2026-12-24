package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ClientNoteRequest;
import com.DM.CRM.dto.responseDto.ClientDelayResponse;
import com.DM.CRM.dto.responseDto.ClientSideResponse;
import com.DM.CRM.dto.responseDto.ClientSummaryResponse;
import com.DM.CRM.dto.responseDto.ClientTimelineResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.Communication;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CommunicationType;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ClientMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CommunicationRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ClientHistoryService;
import com.DM.CRM.service.ClientProfileService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Service
@Transactional
public class ClientProfileServiceImpl implements ClientProfileService {

    private static final Role[] STAFF = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.ACCOUNTANT};

    private final ClientRepository clientRepository;
    private final CommunicationRepository communicationRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientMapper clientMapper;
    private final ClientHistoryService historyService;
    private final AuditService auditService;

    public ClientProfileServiceImpl(ClientRepository clientRepository,
                                    CommunicationRepository communicationRepository,
                                    UserRepository userRepository,
                                    CurrentUserService currentUserService,
                                    ClientAccessService clientAccessService,
                                    ClientMapper clientMapper,
                                    ClientHistoryService historyService,
                                    AuditService auditService) {
        this.clientRepository = clientRepository;
        this.communicationRepository = communicationRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientMapper = clientMapper;
        this.historyService = historyService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public ClientSummaryResponse summary() {
        currentUserService.assertAnyRole(STAFF);
        boolean all = clientAccessService.hasAllClientAccess();
        Collection<Long> ids = all || clientAccessService.accessibleClientIds().isEmpty()
                ? List.of(-1L) : clientAccessService.accessibleClientIds();
        LocalDate monthStart = DateTimeUtil.today().withDayOfMonth(1);
        Instant since = DateTimeUtil.startOfDay(monthStart);

        List<Client> clients = clientRepository.findVisible(all, ids);
        long active = 0;
        long paused = 0;
        long delayed = 0;
        long fresh = 0;
        for (Client client : clients) {
            if (client.getStatus() == EntityStatus.ACTIVE) {
                active++;
            }
            if (client.getStatus() == EntityStatus.PAUSED) {
                paused++;
            }
            if (clientMapper.delayDays(client) > 0) {
                delayed++;
            }
            if (!client.getCreatedAt().isBefore(since)) {
                fresh++;
            }
        }
        return new ClientSummaryResponse(clients.size(), active, paused, delayed, fresh);
    }

    @Override
    @Transactional(readOnly = true)
    public ClientSideResponse side(Long clientId) {
        currentUserService.assertAnyRole(STAFF);
        clientAccessService.assertCanAccess(clientId);
        Client client = findClient(clientId);
        return new ClientSideResponse(
                new ClientDelayResponse(clientMapper.delayDays(client), client.getEndDate()),
                List.of(),
                clientRepository.findPendingApprovals(clientId, PageRequest.of(0, 5)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClientTimelineResponse> timeline(Long clientId, String q, int page, int size) {
        currentUserService.assertAnyRole(STAFF);
        clientAccessService.assertCanAccess(clientId);
        findClient(clientId);
        String search = q == null || q.isBlank() ? null : q.trim();
        Page<Communication> result = communicationRepository.search(clientId, null, search,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        List<ClientTimelineResponse> rows = result.getContent().stream()
                .map(c -> new ClientTimelineResponse(c.getId(), c.getCreatedAt(), c.getLoggedByName(),
                        c.getType().getLabel(), c.getDetail() != null ? c.getDetail() : c.getTitle()))
                .toList();
        return PageResponse.of(rows, result);
    }

    @Override
    public void addNote(Long clientId, ClientNoteRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN, Role.EXECUTIVE);
        clientAccessService.assertCanAccess(clientId);
        Client client = findClient(clientId);

        String body = request.note() != null ? request.note() : request.text();
        if (body == null || body.isBlank()) {
            throw new ValidationException("Write a note first");
        }
        body = body.trim();
        CommunicationType type;
        try {
            type = request.type() == null || request.type().isBlank()
                    ? CommunicationType.NOTE : CommunicationType.fromLabel(request.type().trim());
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Unknown note type");
        }

        Communication note = new Communication();
        note.setClientId(clientId);
        note.setType(type);
        note.setCommDate(DateTimeUtil.today());
        note.setTitle(body.length() > 200 ? body.substring(0, 200) : body);
        note.setDetail(body);
        note.setDone(false);
        note.setLoggedByUserId(currentUserService.getUserId());
        note.setLoggedByName(userRepository.findById(currentUserService.getUserId())
                .map(User::getFullName).orElse("Unknown"));
        communicationRepository.save(note);

        historyService.record(clientId, client.getName(), type.getLabel(), body);
    }

    /** Archive, not delete: invoices, leads and history must stay. Unknown ids (other agency) are ignored. */
    @Override
    public int archive(List<Long> ids) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        int count = 0;
        for (Client client : clientRepository.findAllById(ids)) {
            if (client.getStatus() == EntityStatus.ARCHIVED) {
                continue;
            }
            client.setStatus(EntityStatus.ARCHIVED);
            clientRepository.save(client);
            historyService.record(client.getId(), client.getName(), "Deleted", "Client removed from the list");
            auditService.record(AuditCategory.CLIENT, client.getId(), client.getId(), "Archived client " + client.getName());
            count++;
        }
        return count;
    }

    private Client findClient(Long id) {
        return clientRepository.findById(id).orElseThrow(() -> new NotFoundException("Client not found"));
    }
}