package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.MetaProperties;
import com.DM.CRM.dto.requestDto.MetaFormLinkPatchRequest;
import com.DM.CRM.dto.requestDto.MetaFormLinkRequest;
import com.DM.CRM.dto.responseDto.IntegrationLogResponse;
import com.DM.CRM.dto.responseDto.MetaConnectionResponse;
import com.DM.CRM.dto.responseDto.MetaFormLinkResponse;
import com.DM.CRM.dto.responseDto.MetaFormLinkStatusResponse;
import com.DM.CRM.dto.responseDto.MetaFormResponse;
import com.DM.CRM.dto.responseDto.MetaStatsResponse;
import com.DM.CRM.dto.responseDto.OAuthStartResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.IntegrationLog;
import com.DM.CRM.entity.MetaConnection;
import com.DM.CRM.entity.MetaFormLink;
import com.DM.CRM.entity.OAuthState;
import com.DM.CRM.entity.OAuthToken;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.IntegrationStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.IntegrationMapper;
import com.DM.CRM.provider.MetaProvider;
import com.DM.CRM.provider.dto.MetaAdAccountInfo;
import com.DM.CRM.provider.dto.MetaFormInfo;
import com.DM.CRM.provider.dto.MetaLeadData;
import com.DM.CRM.provider.dto.MetaPageInfo;
import com.DM.CRM.provider.dto.MetaTokenResult;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.IntegrationLogRepository;
import com.DM.CRM.repository.MetaConnectionRepository;
import com.DM.CRM.repository.MetaFormLinkRepository;
import com.DM.CRM.repository.OAuthTokenRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.security.TokenCryptoService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.IntegrationLogService;
import com.DM.CRM.service.MetaIntegrationService;
import com.DM.CRM.service.MetaWebhookService;
import com.DM.CRM.service.OAuthStateService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Step 11: Meta connections, lead-form links and the integration log.
 * Rule order: role check, client access check, work, log line, audit.
 * Tokens are encrypted in the database and are never returned to the browser.
 */
@Service
@Transactional
public class MetaIntegrationServiceImpl implements MetaIntegrationService {

    private static final Role[] ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    private final MetaConnectionRepository connectionRepository;
    private final MetaFormLinkRepository formLinkRepository;
    private final OAuthTokenRepository tokenRepository;
    private final AdAccountRepository adAccountRepository;
    private final CampaignRepository campaignRepository;
    private final IntegrationLogRepository logRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final UserClientAccessRepository userClientAccessRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final MetaProvider metaProvider;
    private final TokenCryptoService tokenCryptoService;
    private final OAuthStateService oauthStateService;
    private final IntegrationLogService logService;
    private final AuditService auditService;
    private final IntegrationMapper mapper;
    private final MetaWebhookService webhookService;
    private final MetaProperties metaProperties;

    public MetaIntegrationServiceImpl(MetaConnectionRepository connectionRepository,
                                      MetaFormLinkRepository formLinkRepository,
                                      OAuthTokenRepository tokenRepository,
                                      AdAccountRepository adAccountRepository,
                                      CampaignRepository campaignRepository,
                                      IntegrationLogRepository logRepository,
                                      ClientRepository clientRepository,
                                      UserRepository userRepository,
                                      UserClientAccessRepository userClientAccessRepository,
                                      CurrentUserService currentUserService,
                                      ClientAccessService clientAccessService,
                                      ClientScopeResolver clientScopeResolver,
                                      MetaProvider metaProvider,
                                      TokenCryptoService tokenCryptoService,
                                      OAuthStateService oauthStateService,
                                      IntegrationLogService logService,
                                      AuditService auditService,
                                      IntegrationMapper mapper,
                                      MetaWebhookService webhookService,
                                      MetaProperties metaProperties) {
        this.connectionRepository = connectionRepository;
        this.formLinkRepository = formLinkRepository;
        this.tokenRepository = tokenRepository;
        this.adAccountRepository = adAccountRepository;
        this.campaignRepository = campaignRepository;
        this.logRepository = logRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.userClientAccessRepository = userClientAccessRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.metaProvider = metaProvider;
        this.tokenCryptoService = tokenCryptoService;
        this.oauthStateService = oauthStateService;
        this.logService = logService;
        this.auditService = auditService;
        this.mapper = mapper;
        this.webhookService = webhookService;
        this.metaProperties = metaProperties;
    }

    // ------------------------------------------------------------------ connections

    @Override
    @Transactional(readOnly = true)
    public List<MetaConnectionResponse> connections(Long clientId) {
        currentUserService.assertAnyRole(ROLES);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        return connectionRepository.search(scope.allClients(), scope.ids(), clientId).stream()
                .map(this::toConnectionResponse)
                .toList();
    }

    @Override
    public OAuthStartResponse startConnect(Long clientId) {
        currentUserService.assertAnyRole(ROLES);
        clientAccessService.assertCanAccess(clientId);
        checkClientExists(clientId);

        String state = oauthStateService.create(clientId, currentUserService.getUserId(), Platform.META);
        String url = metaProvider.buildLoginUrl(state);
        logService.record(clientId, Platform.META, "Connect started", IntegrationLogStatus.SUCCESS, "Meta login opened");
        return new OAuthStartResponse(url, state);
    }

    /**
     * Public callback: nobody is signed in here, the one-time state tells us who started the login.
     * A bad or cancelled login never throws. It writes a log line and sends the browser back with ?meta=error or ?meta=denied.
     * All database writes happen after every Meta call succeeded, so a failure leaves no half-saved connection.
     */
    @Override
    public String completeConnect(String code, String state, String error) {
        String back = metaProperties.frontendReturnUrl();

        OAuthState saved;
        try {
            saved = oauthStateService.consume(state, Platform.META);
        } catch (AppException ex) {
            logService.record(null, Platform.META, "Connect failed", IntegrationLogStatus.ERROR, ex.getMessage());
            return back + "?meta=error";
        }
        Long clientId = saved.getClientId();
        String clientPart = "&client=" + clientId;

        if (error != null && !error.isBlank()) {
            logService.record(clientId, Platform.META, "Connect cancelled", IntegrationLogStatus.WARNING, "Login was cancelled or refused");
            return back + "?meta=denied" + clientPart;
        }

        MetaTokenResult token;
        List<MetaAdAccountInfo> accounts;
        List<MetaPageInfo> pages;
        try {
            token = metaProvider.exchangeCode(code);
            accounts = metaProvider.listAdAccounts(token.accessToken());
            pages = metaProvider.listPages(token.accessToken());
        } catch (RuntimeException ex) {
            logService.record(clientId, Platform.META, "Connect failed", IntegrationLogStatus.ERROR, ex.getMessage());
            return back + "?meta=error" + clientPart;
        }

        OAuthToken tokenRow = new OAuthToken();
        tokenRow.setClientId(clientId);
        tokenRow.setPlatform(Platform.META);
        tokenRow.setExternalUserName(token.userName());
        tokenRow.setAccessTokenEnc(tokenCryptoService.encrypt(token.accessToken()));
        tokenRow.setScopes(token.scopes());
        tokenRow.setExpiresAt(token.expiresAt());
        tokenRow.setStatus(IntegrationStatus.CONNECTED);
        tokenRow.setConnectedBy(saved.getUserId());
        tokenRow = tokenRepository.save(tokenRow);

        AdAccount adAccount = null;
        if (!accounts.isEmpty()) {
            MetaAdAccountInfo info = accounts.get(0);
            adAccount = adAccountRepository.findByClientIdAndPlatformAndExternalId(clientId, Platform.META, info.externalId())
                    .orElseGet(AdAccount::new);
            adAccount.setClientId(clientId);
            adAccount.setPlatform(Platform.META);
            adAccount.setExternalId(info.externalId());
            adAccount.setName(info.name());
            adAccount.setCurrency(info.currency());
            adAccount.setStatus(IntegrationStatus.CONNECTED);
            adAccount.setOauthTokenId(tokenRow.getId());
            adAccount.setLastSyncAt(Instant.now());
            adAccount = adAccountRepository.save(adAccount);
        }

        Set<Long> replacedTokenIds = new HashSet<>();
        for (MetaPageInfo page : pages) {
            MetaConnection connection = connectionRepository.findByClientIdAndPageId(clientId, page.pageId())
                    .orElseGet(MetaConnection::new);
            if (connection.getOauthTokenId() != null) {
                replacedTokenIds.add(connection.getOauthTokenId());
            }
            connection.setClientId(clientId);
            connection.setPageId(page.pageId());
            connection.setPageName(page.pageName());
            connection.setOauthTokenId(tokenRow.getId());
            connection.setAdAccountId(adAccount == null ? null : adAccount.getId());
            connection.setStatus(IntegrationStatus.CONNECTED);
            connectionRepository.save(connection);
        }
        removeUnusedTokens(replacedTokenIds, tokenRow.getId());

        logService.record(clientId, Platform.META, "Connected", IntegrationLogStatus.SUCCESS,
                pages.size() + " page(s) and " + accounts.size() + " ad account(s) connected");
        auditService.record(AuditCategory.SETTINGS, clientId, tokenRow.getId(),
                "Meta connected (" + pages.size() + " page(s), " + accounts.size() + " ad account(s))");
        return back + "?meta=connected" + clientPart;
    }

    @Override
    public void disconnect(Long connectionId) {
        currentUserService.assertAnyRole(ROLES);
        MetaConnection connection = findConnection(connectionId);
        clientAccessService.assertCanAccess(connection.getClientId());

        Long tokenId = connection.getOauthTokenId();
        String pageName = connection.getPageName();
        formLinkRepository.deleteByConnectionId(connectionId);
        connectionRepository.delete(connection);

        // the token (and its ad account) go too, when no other page uses the same login
        if (connectionRepository.findByOauthTokenId(tokenId).isEmpty()) {
            for (AdAccount account : adAccountRepository.findByOauthTokenId(tokenId)) {
                account.setStatus(IntegrationStatus.DISCONNECTED);
                account.setOauthTokenId(null);
                adAccountRepository.save(account);
            }
            tokenRepository.deleteById(tokenId);
        }

        logService.record(connection.getClientId(), Platform.META, "Disconnected", IntegrationLogStatus.SUCCESS, "Page " + pageName + " disconnected");
        auditService.record(AuditCategory.SETTINGS, connection.getClientId(), connectionId, "Meta page disconnected: " + pageName);
    }

    // ------------------------------------------------------------------ forms and form links

    @Override
    @Transactional(readOnly = true)
    public List<MetaFormResponse> forms(Long connectionId) {
        currentUserService.assertAnyRole(ROLES);
        MetaConnection connection = findConnection(connectionId);
        clientAccessService.assertCanAccess(connection.getClientId());

        List<MetaFormInfo> forms = metaProvider.listForms(accessTokenOf(connection), connection.getPageId());
        return forms.stream()
                .map(f -> new MetaFormResponse(f.formId(), f.formName(), f.status(),
                        formLinkRepository.existsByConnectionIdAndFormId(connectionId, f.formId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MetaFormLinkResponse> formLinks(Long clientId) {
        currentUserService.assertAnyRole(ROLES);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        return formLinkRepository.search(scope.allClients(), scope.ids(), clientId).stream()
                .map(this::toFormLinkResponse)
                .toList();
    }

    @Override
    public MetaFormLinkResponse linkForm(MetaFormLinkRequest request) {
        currentUserService.assertAnyRole(ROLES);
        MetaConnection connection = findConnection(request.connectionId());
        clientAccessService.assertCanAccess(connection.getClientId());

        Long clientId = connection.getClientId();
        User owner = checkOwner(clientId, request.ownerUserId());
        if (formLinkRepository.existsByConnectionIdAndFormId(connection.getId(), request.formId())) {
            throw new ConflictException("This form is already linked");
        }
        MetaFormInfo form = metaProvider.listForms(accessTokenOf(connection), connection.getPageId()).stream()
                .filter(f -> f.formId().equals(request.formId()))
                .findFirst()
                .orElseThrow(() -> new ValidationException("This form does not belong to the connected page"));

        MetaFormLink link = new MetaFormLink();
        link.setClientId(clientId);
        link.setConnectionId(connection.getId());
        link.setFormId(form.formId());
        link.setFormName(request.formName() != null && !request.formName().isBlank() ? request.formName().trim() : form.formName());
        checkCampaign(clientId, request.campaignId());
        link.setCampaignId(request.campaignId());
        link.setOwnerUserId(owner.getId());
        link.setActive(true);
        MetaFormLink saved = formLinkRepository.save(link);

        logService.record(clientId, Platform.META, "Form linked", IntegrationLogStatus.SUCCESS,
                "Form " + saved.getFormName() + " linked, leads go to " + owner.getFullName());
        auditService.record(AuditCategory.SETTINGS, clientId, saved.getId(), "Meta form linked: " + saved.getFormName());
        return toFormLinkResponse(saved);
    }

    @Override
    public MetaFormLinkResponse updateFormLink(Long id, MetaFormLinkPatchRequest request) {
        currentUserService.assertAnyRole(ROLES);
        MetaFormLink link = findFormLink(id);
        clientAccessService.assertCanAccess(link.getClientId());

        if (request.ownerUserId() != null) {
            link.setOwnerUserId(checkOwner(link.getClientId(), request.ownerUserId()).getId());
        }
        if (request.campaignId() != null) {
            checkCampaign(link.getClientId(), request.campaignId());
            link.setCampaignId(request.campaignId());
        }
        if (request.active() != null) {
            link.setActive(request.active());
        }
        MetaFormLink saved = formLinkRepository.save(link);

        logService.record(saved.getClientId(), Platform.META, "Form link changed", IntegrationLogStatus.SUCCESS,
                "Form " + saved.getFormName() + (saved.isActive() ? " is active" : " is paused"));
        auditService.record(AuditCategory.SETTINGS, saved.getClientId(), saved.getId(), "Meta form link changed: " + saved.getFormName());
        return toFormLinkResponse(saved);
    }

    @Override
    public void unlinkForm(Long id) {
        currentUserService.assertAnyRole(ROLES);
        MetaFormLink link = findFormLink(id);
        clientAccessService.assertCanAccess(link.getClientId());

        formLinkRepository.delete(link);
        logService.record(link.getClientId(), Platform.META, "Form unlinked", IntegrationLogStatus.SUCCESS, "Form " + link.getFormName() + " unlinked");
        auditService.record(AuditCategory.SETTINGS, link.getClientId(), id, "Meta form unlinked: " + link.getFormName());
    }

    @Override
    @Transactional(readOnly = true)
    public MetaFormLinkStatusResponse formLinkStatus(Long id) {
        currentUserService.assertAnyRole(ROLES);
        MetaFormLink link = findFormLink(id);
        clientAccessService.assertCanAccess(link.getClientId());

        MetaConnection connection = findConnection(link.getConnectionId());
        IntegrationStatus status = mapper.effectiveStatus(connection.getStatus(), tokenRepository.findById(connection.getOauthTokenId()).orElse(null));
        String message;
        boolean healthy = false;
        if (!link.isActive()) {
            message = "This form link is paused. Leads from it are ignored.";
        } else if (status == IntegrationStatus.EXPIRED) {
            message = "The Meta login has expired. Reconnect the page.";
        } else if (status == IntegrationStatus.EXPIRING) {
            healthy = true;
            message = "Working, but the Meta login expires soon. Reconnect the page.";
        } else if (status != IntegrationStatus.CONNECTED) {
            message = "The page is not connected.";
        } else {
            healthy = true;
            message = "Working.";
        }
        return new MetaFormLinkStatusResponse(link.getId(), link.isActive(), healthy, status, link.getLeadsCount(), link.getLastLeadAt(), message);
    }

    @Override
    public MetaFormLinkResponse sendTestLead(Long id) {
        currentUserService.assertAnyRole(ROLES);
        MetaFormLink link = findFormLink(id);
        clientAccessService.assertCanAccess(link.getClientId());

        MetaConnection connection = findConnection(link.getConnectionId());
        MetaLeadData lead = metaProvider.buildTestLead(connection.getPageId(), link.getFormId());
        webhookService.ingest(link, lead, true);
        return toFormLinkResponse(findFormLink(id));
    }

    // ------------------------------------------------------------------ log and stats

    @Override
    @Transactional(readOnly = true)
    public PageResponse<IntegrationLogResponse> log(Long clientId, int page, int size) {
        currentUserService.assertAnyRole(ROLES);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        Page<IntegrationLog> result = logRepository.search(Platform.META, scope.allClients(), scope.ids(), clientId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return PageResponse.of(result.getContent().stream().map(mapper::toLogResponse).toList(), result);
    }

    @Override
    @Transactional(readOnly = true)
    public MetaStatsResponse stats(Long clientId) {
        currentUserService.assertAnyRole(ROLES);
        ClientScope scope = clientScopeResolver.resolve(clientId);

        List<MetaConnection> all = connectionRepository.search(scope.allClients(), scope.ids(), clientId);
        long needAttention = all.stream()
                .map(c -> mapper.effectiveStatus(c.getStatus(), tokenRepository.findById(c.getOauthTokenId()).orElse(null)))
                .filter(s -> s != IntegrationStatus.CONNECTED)
                .count();
        return new MetaStatsResponse(
                all.size(),
                needAttention,
                formLinkRepository.countActive(scope.allClients(), scope.ids()),
                formLinkRepository.sumLeads(scope.allClients(), scope.ids()),
                logRepository.countSince(Platform.META, IntegrationLogStatus.ERROR, Instant.now().minus(24, ChronoUnit.HOURS),
                        scope.allClients(), scope.ids()));
    }

    // ------------------------------------------------------------------ helpers

    private MetaConnectionResponse toConnectionResponse(MetaConnection c) {
        OAuthToken token = tokenRepository.findById(c.getOauthTokenId()).orElse(null);
        AdAccount adAccount = c.getAdAccountId() == null ? null : adAccountRepository.findById(c.getAdAccountId()).orElse(null);
        return mapper.toConnectionResponse(c, token, adAccount, (int) formLinkRepository.countByConnectionId(c.getId()));
    }

    private MetaFormLinkResponse toFormLinkResponse(MetaFormLink l) {
        String pageName = connectionRepository.findById(l.getConnectionId()).map(MetaConnection::getPageName).orElse(null);
        String ownerName = userRepository.findById(l.getOwnerUserId()).map(User::getFullName).orElse(null);
        return mapper.toFormLinkResponse(l, pageName, ownerName);
    }

    /** Decrypts the token of a connection. A token that is already over cannot be used: the user must reconnect. */
    private String accessTokenOf(MetaConnection connection) {
        OAuthToken token = tokenRepository.findById(connection.getOauthTokenId())
                .orElseThrow(() -> new ValidationException("The Meta login is missing. Reconnect the page."));
        if (mapper.effectiveStatus(connection.getStatus(), token) == IntegrationStatus.EXPIRED) {
            throw new ValidationException("The Meta login has expired. Reconnect the page.");
        }
        return tokenCryptoService.decrypt(token.getAccessTokenEnc());
    }

    /** After a reconnect, tokens that no page uses any more are deleted. */
    private void removeUnusedTokens(Set<Long> oldTokenIds, Long newTokenId) {
        for (Long oldId : oldTokenIds) {
            if (!oldId.equals(newTokenId) && connectionRepository.findByOauthTokenId(oldId).isEmpty()) {
                tokenRepository.deleteById(oldId);
            }
        }
    }

    /** The lead owner must be an active agency team member who works on this client (the Owner works on all). */
    private User checkOwner(Long clientId, Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ValidationException("Lead owner not found"));
        if (user.getStatus() != EntityStatus.ACTIVE || !user.getRole().isStaff()) {
            throw new ValidationException("The lead owner must be an active agency team member");
        }
        if (user.getRole() != Role.AGENCY_ADMIN) {
            Client client = clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
            boolean works = userClientAccessRepository.existsByUserIdAndClientId(userId, clientId)
                    || userId.equals(client.getManagerUserId());
            if (!works) {
                throw new ValidationException("The lead owner is not assigned to this client");
            }
        }
        return user;
    }

    private void checkCampaign(Long clientId, Long campaignId) {
        if (campaignId != null && !campaignRepository.existsByIdAndClientId(campaignId, clientId)) {
            throw new ValidationException("Campaign not found for this client");
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private MetaConnection findConnection(Long id) {
        return connectionRepository.findById(id).orElseThrow(() -> new NotFoundException("Meta connection not found"));
    }

    private MetaFormLink findFormLink(Long id) {
        return formLinkRepository.findById(id).orElseThrow(() -> new NotFoundException("Form link not found"));
    }
}