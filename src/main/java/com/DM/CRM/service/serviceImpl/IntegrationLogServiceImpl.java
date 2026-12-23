package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.IntegrationLog;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.repository.IntegrationLogRepository;
import com.DM.CRM.service.IntegrationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IntegrationLogServiceImpl implements IntegrationLogService {

    private final IntegrationLogRepository repository;

    public IntegrationLogServiceImpl(IntegrationLogRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long clientId, Platform platform, String event, IntegrationLogStatus status, String message) {
        if (!com.DM.CRM.tenant.TenantContext.hasAgency()) {
            // public webhook calls (verify, bad signature) come before any agency is known: nothing to attach the line to
            org.slf4j.LoggerFactory.getLogger(IntegrationLogServiceImpl.class).warn("{} {}: {}", platform, event, message);
            return;
        }
        IntegrationLog line = new IntegrationLog();
        line.setClientId(clientId);
        line.setPlatform(platform);
        line.setEvent(event);
        line.setStatus(status);
        line.setMessage(message == null ? null : (message.length() <= 500 ? message : message.substring(0, 497) + "..."));
        repository.save(line);
    }
}
