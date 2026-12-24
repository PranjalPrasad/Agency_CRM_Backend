package com.DM.CRM.service;
import com.DM.CRM.dto.requestDto.ClientContactRequest;
import com.DM.CRM.dto.requestDto.ClientListFilter;
import com.DM.CRM.dto.requestDto.ClientRequest;
import com.DM.CRM.dto.requestDto.ClientStatusRequest;
import com.DM.CRM.dto.requestDto.CommunicationDoneRequest;
import com.DM.CRM.dto.requestDto.CommunicationRequest;
import com.DM.CRM.dto.responseDto.ClientContactResponse;
import com.DM.CRM.dto.responseDto.ClientOverviewResponse;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.CommunicationResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.CommunicationType;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ClientService {

    PageResponse<ClientResponse> list(ClientListFilter filter);

    ClientResponse get(Long id);

    ClientResponse create(ClientRequest request, MultipartFile logo);

    ClientResponse update(Long id, ClientRequest request, MultipartFile logo);

    ClientResponse changeStatus(Long id, ClientStatusRequest request);

    ClientOverviewResponse overview(Long id);

    List<ClientContactResponse> listContacts(Long clientId);

    ClientContactResponse addContact(Long clientId, ClientContactRequest request);

    ClientContactResponse updateContact(Long contactId, ClientContactRequest request);

    void deleteContact(Long contactId);

    PageResponse<CommunicationResponse> listCommunications(Long clientId, CommunicationType type, String q, int page, int size);

    CommunicationResponse logCommunication(Long clientId, CommunicationRequest request);

    CommunicationResponse updateCommunicationDone(Long communicationId, CommunicationDoneRequest request);
}