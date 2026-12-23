package com.DM.CRM.service;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.tenant.TenantContext;
import org.springframework.stereotype.Component;

/**
 * The current agency's own details (invoice header, bank details, report header).
 * Replaces the old AgencyProperties record: same method names, but the values come from the agencies row of
 * whoever is signed in, not from application.properties. Missing values come back as null (name: "Agency").
 */
@Component
public class AgencyProfile {

    private final AgencyRepository agencyRepository;

    public AgencyProfile(AgencyRepository agencyRepository) {
        this.agencyRepository = agencyRepository;
    }

    private Agency agency() {
        Long id = TenantContext.agencyIdOrNull();
        return id == null ? null : agencyRepository.findById(id).orElse(null);
    }

    public String name() {
        Agency a = agency();
        return a == null || a.getName() == null ? "Agency" : a.getName();
    }

    public String gstin() { Agency a = agency(); return a == null ? null : a.getTaxId(); }
    public String state() { Agency a = agency(); return a == null ? null : a.getState(); }
    public String address() { Agency a = agency(); return a == null ? null : a.getAddress(); }
    public String email() { Agency a = agency(); return a == null ? null : a.getEmail(); }
    public String phone() { Agency a = agency(); return a == null ? null : a.getPhone(); }
    public String bankName() { Agency a = agency(); return a == null ? null : a.getBankName(); }
    public String accountName() { Agency a = agency(); return a == null ? null : a.getAccountName(); }
    public String accountNumber() { Agency a = agency(); return a == null ? null : a.getAccountNumber(); }
    public String ifsc() { Agency a = agency(); return a == null ? null : a.getIfsc(); }
    public String upiId() { Agency a = agency(); return a == null ? null : a.getUpiId(); }
}
