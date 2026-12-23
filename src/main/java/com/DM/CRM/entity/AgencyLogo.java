package com.DM.CRM.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** The logo of the current agency. The owner is the agency_id column itself (one row per agency, unique). */
@Entity
@Table(name = "agency_logo")
public class AgencyLogo extends ImageBlob {

    public AgencyLogo() {
    }
}
