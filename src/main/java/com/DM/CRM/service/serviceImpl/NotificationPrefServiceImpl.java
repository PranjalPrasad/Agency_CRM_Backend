package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationPrefRequest;
import com.DM.CRM.dto.requestDto.NotificationPrefsRequest;
import com.DM.CRM.dto.responseDto.NotificationPrefResponse;
import com.DM.CRM.entity.NotificationPref;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.NotificationChannel;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.SettingsMapper;
import com.DM.CRM.repository.NotificationPrefRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.NotificationPrefService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Step 17: the channel table of the Settings screen.
 * Reading and changing: Owner only. isEnabled is for the senders and needs no sign-in.
 */
@Service
@Transactional
public class NotificationPrefServiceImpl implements NotificationPrefService {

    private final CurrentUserService currentUserService;
    private final NotificationPrefRepository prefRepository;
    private final SettingsMapper settingsMapper;
    private final AuditService auditService;

    public NotificationPrefServiceImpl(CurrentUserService currentUserService,
                                       NotificationPrefRepository prefRepository,
                                       SettingsMapper settingsMapper,
                                       AuditService auditService) {
        this.currentUserService = currentUserService;
        this.prefRepository = prefRepository;
        this.settingsMapper = settingsMapper;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationPrefResponse> list() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        return settingsMapper.toPrefResponses(prefRepository.findAll());
    }

    @Override
    public List<NotificationPrefResponse> update(NotificationPrefsRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);

        Set<NotificationType> seen = new HashSet<>();
        for (NotificationPrefRequest item : request.items()) {
            if (!seen.add(item.type())) {
                throw new ValidationException(item.type().getLabel() + " is sent twice");
            }
            if (!item.inApp() && !item.email() && !item.whatsapp()) {
                throw new ValidationException("Keep at least one channel on for: " + item.type().getLabel());
            }
        }

        List<String> changes = new ArrayList<>();
        for (NotificationPrefRequest item : request.items()) {
            Optional<NotificationPref> existing = prefRepository.findByType(item.type());
            NotificationPref pref = existing.orElseGet(NotificationPref::new);
            boolean changed = existing.isEmpty() || pref.isInApp() != item.inApp()
                    || pref.isEmail() != item.email() || pref.isWhatsapp() != item.whatsapp();
            if (!changed) {
                continue;
            }
            pref.setType(item.type());
            pref.setInApp(item.inApp());
            pref.setEmail(item.email());
            pref.setWhatsapp(item.whatsapp());
            prefRepository.save(pref);
            changes.add(item.type().getLabel() + " (" + channels(item) + ")");
        }
        if (!changes.isEmpty()) {
            auditService.record(AuditCategory.SETTINGS, null, null,
                    "Changed notification channels: " + String.join("; ", changes));
        }
        return settingsMapper.toPrefResponses(prefRepository.findAll());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEnabled(NotificationType type, NotificationChannel channel) {
        Optional<NotificationPref> pref = prefRepository.findByType(type);
        if (pref.isEmpty()) {
            return channel == NotificationChannel.IN_APP;
        }
        return switch (channel) {
            case IN_APP -> pref.get().isInApp();
            case EMAIL -> pref.get().isEmail();
            case WHATSAPP -> pref.get().isWhatsapp();
        };
    }

    private static String channels(NotificationPrefRequest item) {
        List<String> on = new ArrayList<>();
        if (item.inApp()) {
            on.add("in-app");
        }
        if (item.email()) {
            on.add("email");
        }
        if (item.whatsapp()) {
            on.add("WhatsApp");
        }
        return String.join(", ", on);
    }
}