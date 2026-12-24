package com.DM.CRM.repository;

import com.DM.CRM.dto.requestDto.ClientListFilter;
import com.DM.CRM.entity.Client;
import com.DM.CRM.enums.EntityStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Only fixed text is joined into the query. Every value from the browser is a named parameter.
 * The agency filter is added by Hibernate (@TenantId).
 */
public class ClientSearchRepositoryImpl implements ClientSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Client> searchList(boolean allClients, Collection<Long> ids, ClientListFilter filter,
                                   EntityStatus status, int page, int size) {
        StringBuilder from = new StringBuilder(" from Client c left join User u on u.id = c.managerUserId where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (!allClients) {
            from.append(" and c.id in :ids");
            params.put("ids", ids);
        }
        if (status != null) {
            from.append(" and c.status = :status");
            params.put("status", status);
        } else {
            from.append(" and c.status <> :archived");
            params.put("archived", EntityStatus.ARCHIVED);
        }
        if (hasText(filter.q())) {
            from.append(" and (lower(c.name) like :q or lower(c.contactName) like :q or lower(c.email) like :q)");
            params.put("q", "%" + filter.q().trim().toLowerCase() + "%");
        }
        if (hasText(filter.industry())) {
            from.append(" and c.industry = :industry");
            params.put("industry", filter.industry().trim());
        }
        if (hasText(filter.country())) {
            from.append(" and c.country = :country");
            params.put("country", filter.country().trim());
        }
        if (hasText(filter.manager())) {
            from.append(" and u.fullName = :manager");
            params.put("manager", filter.manager().trim());
        }
        if (filter.managerId() != null) {
            from.append(" and c.managerUserId = :managerId");
            params.put("managerId", filter.managerId());
        }

        TypedQuery<Client> rows = entityManager.createQuery("select c" + from + orderBy(filter.sort()), Client.class);
        TypedQuery<Long> count = entityManager.createQuery("select count(c)" + from, Long.class);
        for (Map.Entry<String, Object> param : params.entrySet()) {
            rows.setParameter(param.getKey(), param.getValue());
            count.setParameter(param.getKey(), param.getValue());
        }
        rows.setFirstResult(page * size);
        rows.setMaxResults(size);
        return new PageImpl<>(rows.getResultList(), PageRequest.of(page, size), count.getSingleResult());
    }

    private static String orderBy(String sort) {
        String[] parts = (hasText(sort) ? sort : "createdAt,desc").split(",");
        String column = switch (parts[0]) {
            case "name" -> "c.name";
            case "contactName" -> "c.contactName";
            case "plan" -> "c.plan";
            case "manager" -> "u.fullName";
            case "status" -> "c.status";
            default -> "c.createdAt";
        };
        String direction = parts.length > 1 && parts[1].equalsIgnoreCase("asc") ? " asc" : " desc";
        return " order by " + column + direction + ", c.id desc";
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}