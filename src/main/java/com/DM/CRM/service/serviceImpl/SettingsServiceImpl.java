package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.SettingsUpdateRequest;
import com.DM.CRM.dto.responseDto.PublicSettingsResponse;
import com.DM.CRM.dto.responseDto.SettingSectionResponse;
import com.DM.CRM.dto.responseDto.SettingsResponse;
import com.DM.CRM.entity.Setting;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.SettingSection;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.SettingRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.SettingsReader;
import com.DM.CRM.service.SettingsService;
import com.DM.CRM.settings.SettingDefinition;
import com.DM.CRM.settings.SettingDefinitions;
import com.DM.CRM.settings.SettingValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Step 17: agency settings. Owner only.
 * Order of work: role check, section check, every value validated (all problems are reported together),
 * then saved, then ONE audit line that lists what really changed (old to new). Account numbers are masked in the audit log.
 * An empty value for an optional setting deletes the saved row, so the default is used again.
 */
@Service
@Transactional
public class SettingsServiceImpl implements SettingsService {

    private static final int AUDIT_VALUE_LENGTH = 40;

    private final CurrentUserService currentUserService;
    private final SettingRepository settingRepository;
    private final SettingsReader settingsReader;
    private final SettingDefinitions definitions;
    private final SettingValidator validator;
    private final AuditService auditService;

    public SettingsServiceImpl(CurrentUserService currentUserService,
                               SettingRepository settingRepository,
                               SettingsReader settingsReader,
                               SettingDefinitions definitions,
                               SettingValidator validator,
                               AuditService auditService) {
        this.currentUserService = currentUserService;
        this.settingRepository = settingRepository;
        this.settingsReader = settingsReader;
        this.definitions = definitions;
        this.validator = validator;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public SettingsResponse getAll() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        List<SettingSectionResponse> sections = new ArrayList<>();
        for (SettingSection section : SettingSection.values()) {
            sections.add(new SettingSectionResponse(section.name().toLowerCase(), section.getLabel(),
                    settingsReader.section(section)));
        }
        return new SettingsResponse(sections);
    }

    @Override
    public SettingSectionResponse update(String sectionText, SettingsUpdateRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        SettingSection section = parseSection(sectionText);

        Map<String, String> before = settingsReader.section(section);
        Map<String, String> cleaned = clean(section, request.values());
        checkRules(section, before, cleaned);

        for (Map.Entry<String, String> entry : cleaned.entrySet()) {
            save(section, entry.getKey(), entry.getValue());
        }
        settingRepository.flush();

        Map<String, String> after = settingsReader.section(section);
        String changes = describeChanges(section, before, after);
        if (!changes.isEmpty()) {
            auditService.record(AuditCategory.SETTINGS, null, null,
                    "Changed " + section.getLabel() + " settings: " + changes);
        }
        return new SettingSectionResponse(section.name().toLowerCase(), section.getLabel(), after);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicSettingsResponse publicSettings() {
        currentUserService.getUserId();
        Map<String, String> branding = settingsReader.section(SettingSection.BRANDING);
        return new PublicSettingsResponse(
                branding.get("displayName"),
                branding.get("tagline"),
                branding.get("primaryColor"),
                branding.get("logoUrl"),
                Boolean.parseBoolean(branding.get("whitelabel")));
    }

    // ------------------------------------------------------------------ helpers

    private SettingSection parseSection(String text) {
        try {
            return SettingSection.fromLabel(text);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown settings section. Use profile, branding, invoicing, whatsapp or security");
        }
    }

    /** Every key must be known and valid. All problems are collected and reported in one answer. */
    private Map<String, String> clean(SettingSection section, Map<String, String> values) {
        Map<String, String> cleaned = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            Optional<SettingDefinition> definition = definitions.find(section, entry.getKey());
            if (definition.isEmpty()) {
                errors.add("Unknown setting '" + entry.getKey() + "'");
                continue;
            }
            try {
                cleaned.put(entry.getKey(), validator.normalize(definition.get(), entry.getValue()));
            } catch (ValidationException ex) {
                errors.add(ex.getMessage());
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(String.join("; ", errors));
        }
        return cleaned;
    }

    /** Rules that need more than one value. The invoice and proforma prefix must differ, or two documents could share a number. */
    private void checkRules(SettingSection section, Map<String, String> before, Map<String, String> cleaned) {
        if (section == SettingSection.INVOICING) {
            String invoice = cleaned.getOrDefault("invoicePrefix", before.get("invoicePrefix"));
            String proforma = cleaned.getOrDefault("proformaPrefix", before.get("proformaPrefix"));
            if (invoice != null && invoice.equals(proforma)) {
                throw new ValidationException("The invoice prefix and the proforma prefix must be different");
            }
        }
    }

    private void save(SettingSection section, String key, String value) {
        Optional<Setting> existing = settingRepository.findBySectionAndSettingKey(section, key);
        if (value.isEmpty()) {
            existing.ifPresent(settingRepository::delete);
            return;
        }
        Setting setting = existing.orElseGet(Setting::new);
        setting.setSection(section);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        settingRepository.save(setting);
    }

    private String describeChanges(SettingSection section, Map<String, String> before, Map<String, String> after) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> entry : after.entrySet()) {
            String oldValue = before.getOrDefault(entry.getKey(), "");
            String newValue = entry.getValue();
            if (oldValue.equals(newValue)) {
                continue;
            }
            boolean sensitive = definitions.find(section, entry.getKey()).map(SettingDefinition::sensitive).orElse(false);
            parts.add(entry.getKey() + " " + show(oldValue, sensitive) + " to " + show(newValue, sensitive));
        }
        return String.join("; ", parts);
    }

    private static String show(String value, boolean sensitive) {
        if (value.isEmpty()) {
            return "(empty)";
        }
        if (sensitive) {
            return value.length() > 4 ? "****" + value.substring(value.length() - 4) : "****";
        }
        String oneLine = value.replace('\n', ' ');
        return oneLine.length() > AUDIT_VALUE_LENGTH ? oneLine.substring(0, AUDIT_VALUE_LENGTH) + "..." : oneLine;
    }
}