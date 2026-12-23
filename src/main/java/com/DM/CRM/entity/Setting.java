package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.SettingSection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * One changed agency setting. Agency wide (not tied to a client). No row means the default value is used.
 * Values are changed ONLY in SettingsService, which validates them and writes the audit log.
 */
@Entity
@Table(name = "settings")
public class Setting extends TenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "section", nullable = false, length = 30)
    private SettingSection section;

    @Column(name = "setting_key", nullable = false, length = 60)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, length = 1000)
    private String settingValue;

    public Setting() {
    }

    public SettingSection getSection() { return section; }
    public void setSection(SettingSection section) { this.section = section; }

    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }

    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
}
