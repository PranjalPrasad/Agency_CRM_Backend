package com.DM.CRM.repository;

import com.DM.CRM.dto.requestDto.ClientListFilter;
import com.DM.CRM.entity.Client;
import com.DM.CRM.enums.EntityStatus;
import org.springframework.data.domain.Page;

import java.util.Collection;

/** Client list with screen filters and a whitelisted sort, including sort by manager name. */
public interface ClientSearchRepository {

    Page<Client> searchList(boolean allClients, Collection<Long> ids, ClientListFilter filter, EntityStatus status,
                            int page, int size);
}