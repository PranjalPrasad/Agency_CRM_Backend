package com.DM.CRM.mapper;

import com.DM.CRM.dto.responseDto.ClientContactResponse;
import com.DM.CRM.dto.responseDto.ClientCountRow;
import com.DM.CRM.dto.responseDto.ClientLogoVersion;
import com.DM.CRM.dto.responseDto.ClientSpendRow;
import com.DM.CRM.dto.responseDto.ClientStatsResponse;
import com.DM.CRM.dto.responseDto.OptionResponse;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.CommunicationResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.ClientContact;
import com.DM.CRM.entity.Communication;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.CommunicationType;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.repository.ClientLogoRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Entity to response, written by hand, for clients, contacts and communications.
 */
@Component
public class ClientMapper {

    private final UserRepository userRepository;

    private final ClientRepository clientRepository;
    private final ClientLogoRepository clientLogoRepository;

    public ClientMapper(UserRepository userRepository, ClientRepository clientRepository,
                        ClientLogoRepository clientLogoRepository) {
        this.userRepository = userRepository;
        this.clientRepository = clientRepository;
        this.clientLogoRepository = clientLogoRepository;
    }

    public ClientResponse toResponse(Client client) {
        return toResponses(List.of(client)).get(0);
    }

    /** A fixed number of queries for the whole page, not one set per client. */
    public List<ClientResponse> toResponses(List<Client> clients) {
        if (clients.isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        Set<Long> managerIds = new HashSet<>();
        for (Client client : clients) {
            ids.add(client.getId());
            if (client.getManagerUserId() != null) {
                managerIds.add(client.getManagerUserId());
            }
        }
        Map<Long, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(managerIds)) {
            names.put(user.getId(), user.getFullName());
        }
        Map<Long, String> logos = new HashMap<>();
        for (ClientLogoVersion logo : clientLogoRepository.findVersions(ids)) {
            // the version makes the browser load a changed logo again
            logos.put(logo.clientId(), "/api/clients/" + logo.clientId() + "/logo?thumb=true&v="
                    + logo.sha256().substring(0, 8));
        }
        Map<Long, Long> campaigns = new HashMap<>();
        for (ClientCountRow row : clientRepository.countCampaigns(ids)) {
            campaigns.put(row.clientId(), row.total());
        }
        Map<Long, Long> leads = new HashMap<>();
        for (ClientCountRow row : clientRepository.countLeads(ids)) {
            leads.put(row.clientId(), row.total());
        }
        Map<Long, BigDecimal> spend = new HashMap<>();
        for (ClientSpendRow row : clientRepository.sumSpend(ids)) {
            spend.put(row.clientId(), row.total());
        }
        List<ClientResponse> out = new ArrayList<>();
        for (Client client : clients) {
            Long id = client.getId();
            Long managerId = client.getManagerUserId();
            OptionResponse manager = managerId == null || names.get(managerId) == null
                    ? null : new OptionResponse(managerId, names.get(managerId));
            ClientStatsResponse stats = new ClientStatsResponse(campaigns.getOrDefault(id, 0L),
                    spend.getOrDefault(id, BigDecimal.ZERO), leads.getOrDefault(id, 0L));
            out.add(build(client, manager, logos.get(id), stats));
        }
        return out;
    }

    /** Days past the end date. A completed or archived project is never "delayed". */
    public long delayDays(Client client) {
        LocalDate end = client.getEndDate();
        if (end == null || client.getStatus() == EntityStatus.COMPLETED || client.getStatus() == EntityStatus.ARCHIVED) {
            return 0;
        }
        LocalDate today = DateTimeUtil.today();
        return end.isBefore(today) ? DateTimeUtil.daysBetween(end, today) : 0;
    }

    public ClientContactResponse toResponse(ClientContact contact) {
        return new ClientContactResponse(
                contact.getId(),
                contact.getClientId(),
                contact.getName(),
                contact.getDesignation(),
                contact.getDesignation(),
                contact.getPhone(),
                contact.getEmail(),
                contact.isPrimaryContact());
    }

    public List<ClientContactResponse> toContactResponses(List<ClientContact> contacts) {
        return contacts.stream().map(this::toResponse).toList();
    }

    public CommunicationResponse toResponse(Communication comm) {
        long overdueDays = 0;
        if (comm.getType() == CommunicationType.COMMITMENT && !comm.isDone() && comm.getDueDate() != null) {
            LocalDate today = DateTimeUtil.today();
            if (comm.getDueDate().isBefore(today)) {
                overdueDays = DateTimeUtil.daysBetween(comm.getDueDate(), today);
            }
        }
        return new CommunicationResponse(
                comm.getId(),
                comm.getClientId(),
                comm.getType(),
                comm.getType().getLabel(),
                comm.getVia(),
                comm.getDirection(),
                comm.getCommDate(),
                comm.getTitle(),
                comm.getDetail(),
                comm.getChangeText(),
                comm.getDueDate(),
                comm.isDone(),
                comm.getDoneAt(),
                overdueDays,
                comm.getLoggedByUserId(),
                comm.getLoggedByName(),
                comm.getCreatedAt());
    }

    public List<CommunicationResponse> toCommunicationResponses(List<Communication> rows) {
        return rows.stream().map(this::toResponse).toList();
    }

    private ClientResponse build(Client client, OptionResponse manager, String logoPath, ClientStatsResponse stats) {
        return new ClientResponse(
                client.getId(),
                client.getName(),
                client.getIndustry(),
                client.getContactName(),
                client.getPhone(),
                client.getEmail(),
                client.getWebsite(),
                client.getGstin(),
                client.getAddress(),
                client.getCity(),
                client.getState(),
                client.getServiceScope(),
                client.getPaymentMethod(),
                client.getManagerUserId(),
                manager,
                client.getStatus(),
                client.getStatus().getLabel(),
                client.getClientSince(),
                client.getCreatedAt(),
                client.getCountry(),
                client.getCurrency(),
                client.getTimeZone(),
                client.getBusinessType(),
                client.getPlan(),
                client.getTaxId(),
                client.getPackageLink(),
                client.getStartDate(),
                client.getEndDate(),
                delayDays(client),
                logoPath,
                List.of(),
                stats);
    }
}