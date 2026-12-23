package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.config.InvoiceProperties;
import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.entity.Setting;
import com.DM.CRM.enums.SettingSection;
import com.DM.CRM.repository.SettingRepository;
import com.DM.CRM.service.SettingsReader;
import com.DM.CRM.settings.SettingDefinition;
import com.DM.CRM.settings.SettingDefinitions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Saved value if there is one, otherwise the default from application properties (AgencyProfile, InvoiceProperties,
 * SecurityProperties). So a fresh database behaves exactly like before Settings existed.
 */
@Service
@Transactional(readOnly = true)
public class SettingsReaderImpl implements SettingsReader {

    private final SettingRepository settingRepository;
    private final SettingDefinitions definitions;
    private final AgencyProfile agency;
    private final InvoiceProperties invoice;
    private final SecurityProperties security;

    public SettingsReaderImpl(SettingRepository settingRepository,
                              SettingDefinitions definitions,
                              AgencyProfile agency,
                              InvoiceProperties invoice,
                              SecurityProperties security) {
        this.settingRepository = settingRepository;
        this.definitions = definitions;
        this.agency = agency;
        this.invoice = invoice;
        this.security = security;
    }

    @Override
    public Map<String, String> section(SettingSection section) {
        Map<String, String> defaults = defaults(section);
        Map<String, String> result = new LinkedHashMap<>();
        for (SettingDefinition definition : definitions.forSection(section)) {
            result.put(definition.key(), defaults.getOrDefault(definition.key(), ""));
        }
        for (Setting saved : settingRepository.findBySection(section)) {
            if (result.containsKey(saved.getSettingKey())) {
                result.put(saved.getSettingKey(), saved.getSettingValue());
            }
        }
        return result;
    }

    @Override
    public String get(SettingSection section, String key) {
        return section(section).getOrDefault(key, "");
    }

    @Override
    public int getInt(SettingSection section, String key) {
        return Integer.parseInt(get(section, key));
    }

    @Override
    public boolean getBoolean(SettingSection section, String key) {
        return Boolean.parseBoolean(get(section, key));
    }

    /** Defaults come from the properties files. Anything not listed here has the default "" (or false). */
    private Map<String, String> defaults(SettingSection section) {
        Map<String, String> map = new HashMap<>();
        switch (section) {
            case PROFILE:
                put(map, "agencyName", agency.name());
                put(map, "email", agency.email());
                put(map, "phone", agency.phone());
                put(map, "state", agency.state());
                break;
            case BRANDING:
                put(map, "displayName", agency.name());
                put(map, "primaryColor", "#1D4ED8");
                put(map, "whitelabel", "false");
                break;
            case INVOICING:
                put(map, "gstin", agency.gstin());
                put(map, "state", agency.state());
                put(map, "address", agency.address());
                put(map, "bankName", agency.bankName());
                put(map, "accountName", agency.accountName());
                put(map, "accountNumber", agency.accountNumber());
                put(map, "ifsc", agency.ifsc());
                put(map, "upiId", agency.upiId());
                put(map, "invoicePrefix", invoice.invoicePrefix());
                put(map, "proformaPrefix", invoice.proformaPrefix());
                put(map, "dueDays", String.valueOf(invoice.dueDays()));
                put(map, "sacCode", invoice.sacCode());
                put(map, "terms", invoice.terms());
                put(map, "remindBeforeDays", "3");
                put(map, "overdueEveryDays", "3");
                break;
            case WHATSAPP:
                put(map, "enabled", "false");
                break;
            case SECURITY:
                put(map, "maxFailedLogins", String.valueOf(security.maxFailedLogins()));
                put(map, "lockMinutes", String.valueOf(security.lockMinutes()));
                put(map, "idleTimeoutMinutes", String.valueOf(security.idleTimeoutMinutes()));
                put(map, "mfaRequiredForStaff", "false");
                break;
            default:
                break;
        }
        return map;
    }

    private static void put(Map<String, String> map, String key, String value) {
        map.put(key, value == null ? "" : value);
    }
}
