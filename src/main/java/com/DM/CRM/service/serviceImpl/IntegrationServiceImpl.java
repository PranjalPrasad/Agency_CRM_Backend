package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.GoogleProperties;
import com.DM.CRM.dto.responseDto.AdAccountResponse;
import com.DM.CRM.dto.responseDto.OAuthStartResponse;
import com.DM.CRM.dto.responseDto.ServiceStatusResponse;
import com.DM.CRM.dto.responseDto.ServiceTestResponse;
import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.OAuthState;
import com.DM.CRM.entity.OAuthToken;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.IntegrationStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.NotConfiguredException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.mapper.IntegrationMapper;
import com.DM.CRM.provider.AiProvider;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.GoogleAdsProvider;
import com.DM.CRM.provider.MetaProvider;
import com.DM.CRM.provider.PaymentProvider;
import com.DM.CRM.provider.WhatsAppProvider;
import com.DM.CRM.provider.dto.GoogleAccountInfo;
import com.DM.CRM.provider.dto.GoogleTokenResult;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.OAuthTokenRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.security.TokenCryptoService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.IntegrationLogService;
import com.DM.CRM.service.IntegrationService;
import com.DM.CRM.service.OAuthStateService;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Step 11: the Services list, the Test button and Google login.
 * A service is "live" when its app.provider.xxx value is not the default (mock, log, demo or local).
 */
@Service
@Transactional
public class IntegrationServiceImpl implements IntegrationService {

    private static final Role[] ADMIN = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final Role[] CONNECT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    /** key, screen name, property name, default (offline) value */
    private static final String[][] SERVICES = {
            {"meta", "Meta Marketing API and Lead Ads", "app.provider.meta", "mock"},
            {"google", "Google Ads", "app.provider.google", "mock"},
            {"email", "Email", "app.provider.email", "log"},
            {"whatsapp", "WhatsApp Business", "app.provider.whatsapp", "mock"},
            {"payment", "Razorpay payments", "app.provider.payment", "mock"},
            {"storage", "File storage", "app.provider.storage", "local"},
            {"ai", "Gemini AI", "app.provider.ai", "demo"}
    };

    private final Environment environment;
    private final MetaProvider metaProvider;
    private final GoogleAdsProvider googleProvider;
    private final EmailProvider emailProvider;
    private final WhatsAppProvider whatsAppProvider;
    private final PaymentProvider paymentProvider;
    private final AiProvider aiProvider;
    private final GoogleProperties googleProperties;
    private final AdAccountRepository adAccountRepository;
    private final OAuthTokenRepository tokenRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final TokenCryptoService tokenCryptoService;
    private final OAuthStateService oauthStateService;
    private final IntegrationLogService logService;
    private final AuditService auditService;
    private final IntegrationMapper mapper;

    public IntegrationServiceImpl(Environment environment,
                                  MetaProvider metaProvider,
                                  GoogleAdsProvider googleProvider,
                                  EmailProvider emailProvider,
                                  WhatsAppProvider whatsAppProvider,
                                  PaymentProvider paymentProvider,
                                  AiProvider aiProvider,
                                  GoogleProperties googleProperties,
                                  AdAccountRepository adAccountRepository,
                                  OAuthTokenRepository tokenRepository,
                                  ClientRepository clientRepository,
                                  CurrentUserService currentUserService,
                                  ClientAccessService clientAccessService,
                                  ClientScopeResolver clientScopeResolver,
                                  TokenCryptoService tokenCryptoService,
                                  OAuthStateService oauthStateService,
                                  IntegrationLogService logService,
                                  AuditService auditService,
                                  IntegrationMapper mapper) {
        this.environment = environment;
        this.metaProvider = metaProvider;
        this.googleProvider = googleProvider;
        this.emailProvider = emailProvider;
        this.whatsAppProvider = whatsAppProvider;
        this.paymentProvider = paymentProvider;
        this.aiProvider = aiProvider;
        this.googleProperties = googleProperties;
        this.adAccountRepository = adAccountRepository;
        this.tokenRepository = tokenRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.tokenCryptoService = tokenCryptoService;
        this.oauthStateService = oauthStateService;
        this.logService = logService;
        this.auditService = auditService;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ services list and test

    @Override
    @Transactional(readOnly = true)
    public List<ServiceStatusResponse> services() {
        currentUserService.assertAnyRole(ADMIN);
        return java.util.Arrays.stream(SERVICES)
                .map(row -> {
                    String mode = environment.getProperty(row[2], row[3]);
                    return new ServiceStatusResponse(row[0], row[1], mode, !row[3].equals(mode));
                })
                .toList();
    }

    @Override
    public ServiceTestResponse test(String key) {
        currentUserService.assertAnyRole(ADMIN);
        String[] row = findService(key);
        String mode = environment.getProperty(row[2], row[3]);
        Platform platform = platformOf(key);
        try {
            switch (key) {
                case "meta" -> metaProvider.ping();
                case "google" -> googleProvider.ping();
                case "email" -> emailProvider.ping();
                case "whatsapp" -> whatsAppProvider.ping();
                case "payment" -> paymentProvider.ping();
                case "ai" -> aiProvider.ping();
                default -> {
                    // storage: the local folder is created on first upload, nothing to ping
                }
            }
        } catch (NotConfiguredException ex) {
            if (platform != null) {
                logService.record(null, platform, "Test failed", IntegrationLogStatus.WARNING, ex.getMessage());
            }
            return new ServiceTestResponse(key, false, ex.getMessage());
        }
        if (platform != null) {
            logService.record(null, platform, "Test passed", IntegrationLogStatus.SUCCESS, row[1] + " works (" + mode + " mode)");
        }
        return new ServiceTestResponse(key, true, row[1] + " works (" + mode + " mode)");
    }

    // ------------------------------------------------------------------ Google

    @Override
    public OAuthStartResponse startGoogle(Long clientId) {
        currentUserService.assertAnyRole(CONNECT);
        clientAccessService.assertCanAccess(clientId);
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        String state = oauthStateService.create(clientId, currentUserService.getUserId(), Platform.GOOGLE);
        String url = googleProvider.buildLoginUrl(state);
        logService.record(clientId, Platform.GOOGLE, "Connect started", IntegrationLogStatus.SUCCESS, "Google login opened");
        return new OAuthStartResponse(url, state);
    }

    /** Public callback, same rules as the Meta one: never throws for a bad login, writes a log line, returns where to go. */
    @Override
    public String completeGoogle(String code, String state, String error) {
        String back = googleProperties.frontendReturnUrl();

        OAuthState saved;
        try {
            saved = oauthStateService.consume(state, Platform.GOOGLE);
        } catch (AppException ex) {
            logService.record(null, Platform.GOOGLE, "Connect failed", IntegrationLogStatus.ERROR, ex.getMessage());
            return back + "?google=error";
        }
        Long clientId = saved.getClientId();
        String clientPart = "&client=" + clientId;

        if (error != null && !error.isBlank()) {
            logService.record(clientId, Platform.GOOGLE, "Connect cancelled", IntegrationLogStatus.WARNING, "Login was cancelled or refused");
            return back + "?google=denied" + clientPart;
        }

        GoogleTokenResult token;
        List<GoogleAccountInfo> accounts;
        try {
            token = googleProvider.exchangeCode(code);
            accounts = googleProvider.listAccounts(token.accessToken());
        } catch (RuntimeException ex) {
            logService.record(clientId, Platform.GOOGLE, "Connect failed", IntegrationLogStatus.ERROR, ex.getMessage());
            return back + "?google=error" + clientPart;
        }

        OAuthToken tokenRow = new OAuthToken();
        tokenRow.setClientId(clientId);
        tokenRow.setPlatform(Platform.GOOGLE);
        tokenRow.setExternalUserName(token.userName());
        tokenRow.setAccessTokenEnc(tokenCryptoService.encrypt(token.accessToken()));
        tokenRow.setRefreshTokenEnc(token.refreshToken() == null ? null : tokenCryptoService.encrypt(token.refreshToken()));
        tokenRow.setExpiresAt(token.expiresAt());
        tokenRow.setStatus(IntegrationStatus.CONNECTED);
        tokenRow.setConnectedBy(saved.getUserId());
        tokenRow = tokenRepository.save(tokenRow);

        for (GoogleAccountInfo info : accounts) {
            AdAccount account = adAccountRepository.findByClientIdAndPlatformAndExternalId(clientId, Platform.GOOGLE, info.customerId())
                    .orElseGet(AdAccount::new);
            account.setClientId(clientId);
            account.setPlatform(Platform.GOOGLE);
            account.setExternalId(info.customerId());
            account.setName(info.name());
            account.setCurrency(info.currency());
            account.setStatus(IntegrationStatus.CONNECTED);
            account.setOauthTokenId(tokenRow.getId());
            account.setLastSyncAt(Instant.now());
            adAccountRepository.save(account);
        }

        logService.record(clientId, Platform.GOOGLE, "Connected", IntegrationLogStatus.SUCCESS, accounts.size() + " Google Ads account(s) connected");
        auditService.record(AuditCategory.SETTINGS, clientId, tokenRow.getId(), "Google Ads connected (" + accounts.size() + " account(s))");
        return back + "?google=connected" + clientPart;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdAccountResponse> googleAccounts(Long clientId) {
        currentUserService.assertAnyRole(CONNECT);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        return adAccountRepository.search(Platform.GOOGLE, scope.allClients(), scope.ids(), clientId).stream()
                .map(a -> mapper.toAdAccountResponse(a, a.getOauthTokenId() == null ? null : tokenRepository.findById(a.getOauthTokenId()).orElse(null)))
                .toList();
    }

    // ------------------------------------------------------------------ helpers

    private static String[] findService(String key) {
        for (String[] row : SERVICES) {
            if (row[0].equals(key)) {
                return row;
            }
        }
        throw new NotFoundException("Unknown service: " + key);
    }

    /** The integration log only knows the ad and WhatsApp platforms. Other services are not logged. */
    private static Platform platformOf(String key) {
        return switch (key) {
            case "meta" -> Platform.META;
            case "google" -> Platform.GOOGLE;
            case "whatsapp" -> Platform.WHATSAPP;
            default -> null;
        };
    }
}