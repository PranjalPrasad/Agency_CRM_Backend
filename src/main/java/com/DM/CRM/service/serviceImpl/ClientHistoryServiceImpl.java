package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ClientHistoryResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.ClientHistory;
import com.DM.CRM.entity.User;
import com.DM.CRM.repository.ClientHistoryRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.ClientHistoryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Service
@Transactional
public class ClientHistoryServiceImpl implements ClientHistoryService {

    private final ClientHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;

    public ClientHistoryServiceImpl(ClientHistoryRepository historyRepository, UserRepository userRepository,
                                    CurrentUserService currentUserService, ClientAccessService clientAccessService) {
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
    }

    @Override
    public void record(Long clientId, String clientName, String action, String detail) {
        ClientHistory row = new ClientHistory();
        row.setClientId(clientId);
        row.setClientName(clientName);
        row.setAction(action.length() > 30 ? action.substring(0, 30) : action);
        row.setDetail(detail);
        row.setActorName(userRepository.findById(currentUserService.getUserId()).map(User::getFullName).orElse("Unknown"));
        historyRepository.save(row);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ClientHistoryResponse> history(Long clientId, int page, int size) {
        if (clientId != null) {
            clientAccessService.assertCanAccess(clientId);
        }
        boolean all = clientAccessService.hasAllClientAccess();
        Collection<Long> ids = all || clientAccessService.accessibleClientIds().isEmpty()
                ? List.of(-1L) : clientAccessService.accessibleClientIds();
        Page<ClientHistory> result = historyRepository.search(all, ids, clientId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        List<ClientHistoryResponse> rows = result.getContent().stream()
                .map(h -> new ClientHistoryResponse(h.getId(), h.getClientId(), h.getClientName(), h.getAction(),
                        h.getDetail(), h.getActorName(), h.getCreatedAt()))
                .toList();
        return PageResponse.of(rows, result);
    }
}