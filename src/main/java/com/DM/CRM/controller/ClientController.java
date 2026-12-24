package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ClientContactRequest;
import com.DM.CRM.dto.requestDto.ClientListFilter;
import com.DM.CRM.dto.requestDto.ClientRequest;
import com.DM.CRM.dto.requestDto.ClientStatusRequest;
import com.DM.CRM.dto.requestDto.CommunicationDoneRequest;
import com.DM.CRM.dto.requestDto.CommunicationRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ClientContactResponse;
import com.DM.CRM.dto.responseDto.ClientOverviewResponse;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.CommunicationResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.CommunicationType;
import com.DM.CRM.service.ClientService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Step 5 endpoints: clients, contacts, communication timeline.
 * Controller only validates and calls one service method. All rules live in ClientService.
 */
@RestController
@RequestMapping("/api")
public class ClientController {

    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    // ---------------- clients

    @GetMapping("/clients")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<ClientResponse>> list(ClientListFilter filter) {
        return ApiResponse.success(clientService.list(filter));
    }

    @PostMapping(value = "/clients", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<ClientResponse> create(@Valid @RequestPart("data") ClientRequest request,
                                              @RequestPart(value = "logo", required = false) MultipartFile logo) {
        return ApiResponse.success(clientService.create(request, logo), "Client created");
    }

    @GetMapping("/clients/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ClientResponse> get(@PathVariable Long id) {
        return ApiResponse.success(clientService.get(id));
    }

    @PutMapping(value = "/clients/{id}", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ClientResponse> update(@PathVariable Long id,
                                              @Valid @RequestPart("data") ClientRequest request,
                                              @RequestPart(value = "logo", required = false) MultipartFile logo) {
        return ApiResponse.success(clientService.update(id, request, logo), "Client updated");
    }

    @PatchMapping("/clients/{id}/status")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<ClientResponse> changeStatus(@PathVariable Long id, @Valid @RequestBody ClientStatusRequest request) {
        return ApiResponse.success(clientService.changeStatus(id, request), "Client status changed");
    }

    @GetMapping("/clients/{id}/overview")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ClientOverviewResponse> overview(@PathVariable Long id) {
        return ApiResponse.success(clientService.overview(id));
    }

    // ---------------- contacts

    @GetMapping("/clients/{id}/contacts")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ClientContactResponse>> listContacts(@PathVariable Long id) {
        return ApiResponse.success(clientService.listContacts(id));
    }

    @PostMapping("/clients/{id}/contacts")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ClientContactResponse> addContact(@PathVariable Long id,
                                                         @Valid @RequestBody ClientContactRequest request) {
        return ApiResponse.success(clientService.addContact(id, request), "Contact added");
    }

    @PutMapping("/client-contacts/{contactId}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ClientContactResponse> updateContact(@PathVariable Long contactId,
                                                            @Valid @RequestBody ClientContactRequest request) {
        return ApiResponse.success(clientService.updateContact(contactId, request), "Contact updated");
    }

    @DeleteMapping("/client-contacts/{contactId}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<Void> deleteContact(@PathVariable Long contactId) {
        clientService.deleteContact(contactId);
        return ApiResponse.success(null, "Contact deleted");
    }

    // ---------------- communications

    @GetMapping("/clients/{id}/communications")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','ACCOUNTANT')")
    public ApiResponse<PageResponse<CommunicationResponse>> listCommunications(@PathVariable Long id,
                                                                               @RequestParam(required = false) CommunicationType type,
                                                                               @RequestParam(required = false) String q,
                                                                               @RequestParam(defaultValue = "0") int page,
                                                                               @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(clientService.listCommunications(id, type, q, page, size));
    }

    @PostMapping("/clients/{id}/communications")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CommunicationResponse> logCommunication(@PathVariable Long id,
                                                               @Valid @RequestBody CommunicationRequest request) {
        return ApiResponse.success(clientService.logCommunication(id, request), "Saved to the communication timeline");
    }

    @PatchMapping("/communications/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CommunicationResponse> updateCommunicationDone(@PathVariable Long id,
                                                                      @Valid @RequestBody CommunicationDoneRequest request) {
        return ApiResponse.success(clientService.updateCommunicationDone(id, request), "Commitment updated");
    }
}