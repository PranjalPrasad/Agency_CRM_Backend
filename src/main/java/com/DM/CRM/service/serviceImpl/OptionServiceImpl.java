package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.OptionResponse;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.service.OptionService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class OptionServiceImpl implements OptionService {

    private static final PageRequest LIMIT = PageRequest.of(0, 100);

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final ClientAccessService clientAccessService;

    public OptionServiceImpl(UserRepository userRepository, ClientRepository clientRepository,
                             ClientAccessService clientAccessService) {
        this.userRepository = userRepository;
        this.clientRepository = clientRepository;
        this.clientAccessService = clientAccessService;
    }

    @Override
    public List<OptionResponse> users(String q) {
        return userRepository.findOptions(q == null ? "" : q.trim(), LIMIT);
    }

    @Override
    public List<OptionResponse> clients(String q) {
        boolean all = clientAccessService.hasAllClientAccess();
        Set<Long> ids = all ? Set.of() : clientAccessService.accessibleClientIds();
        if (!all && ids.isEmpty()) {
            return List.of();
        }
        // an empty IN list is not safe in every database, so a dummy id is passed when the filter is off
        return clientRepository.findOptions(q == null ? "" : q.trim(), all, all ? Set.of(-1L) : ids, LIMIT);
    }
}