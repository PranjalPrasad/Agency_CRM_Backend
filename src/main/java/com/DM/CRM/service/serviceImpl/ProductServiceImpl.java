package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.PriceChangeRequest;
import com.DM.CRM.dto.requestDto.ProductRequest;
import com.DM.CRM.dto.requestDto.ProductStatusRequest;
import com.DM.CRM.dto.requestDto.ProductUpdateRequest;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.ProductPriceHistoryResponse;
import com.DM.CRM.dto.responseDto.ProductResponse;
import com.DM.CRM.entity.Category;
import com.DM.CRM.entity.Product;
import com.DM.CRM.entity.ProductPriceHistory;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.ProductType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.event.PriceChangedEvent;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ProductMapper;
import com.DM.CRM.repository.CategoryRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.ProductPriceHistoryRepository;
import com.DM.CRM.repository.ProductRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ProductService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Step 6: products, prices and price history.
 * Rule order: role check, client access check, work, audit, event.
 * Golden rule: the price changes ONLY in changePrice(), which saves history, writes the audit row and
 * publishes PriceChangedEvent. Step 9 and Step 10 listen to that event.
 */
@Service
@Transactional
public class ProductServiceImpl implements ProductService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN};
    private static final Role[] CAN_CHANGE_PRICE = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN};

    private final ProductRepository productRepository;
    private final ProductPriceHistoryRepository historyRepository;
    private final CategoryRepository categoryRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ProductMapper productMapper;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public ProductServiceImpl(ProductRepository productRepository,
                              ProductPriceHistoryRepository historyRepository,
                              CategoryRepository categoryRepository,
                              ClientRepository clientRepository,
                              CurrentUserService currentUserService,
                              ClientAccessService clientAccessService,
                              ProductMapper productMapper,
                              AuditService auditService,
                              ApplicationEventPublisher eventPublisher) {
        this.productRepository = productRepository;
        this.historyRepository = historyRepository;
        this.categoryRepository = categoryRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.productMapper = productMapper;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(Long clientId, String q, Long categoryId, ProductType type,
                                              EntityStatus status, int page, int size) {
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("name").ascending());
        Page<Product> result = productRepository.search(clientId, blankToNull(q), categoryId, type, status, pageable);
        return PageResponse.of(productMapper.toProductResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        return productMapper.toResponse(product);
    }

    @Override
    public ProductResponse create(Long clientId, ProductRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        checkClientExists(clientId);
        String name = request.name().trim();
        if (productRepository.existsByClientIdAndNameIgnoreCase(clientId, name)) {
            throw new ConflictException("This client already has a product with this name");
        }
        checkCategory(clientId, request.categoryId());
        BigDecimal offer = normalizeOffer(request.regularPrice(), request.offerPrice());

        Product product = new Product();
        product.setClientId(clientId);
        product.setCategoryId(request.categoryId());
        product.setName(name);
        product.setType(request.type());
        product.setUnit(blankToNull(request.unit()));
        product.setDescription(blankToNull(request.description()));
        product.setRegularPrice(request.regularPrice());
        product.setOfferPrice(offer);
        product.setStatus(EntityStatus.ACTIVE);
        Product saved = productRepository.save(product);

        // first history line: product added at this price (no old price)
        ProductPriceHistory first = new ProductPriceHistory();
        first.setClientId(clientId);
        first.setProductId(saved.getId());
        first.setNewRegularPrice(saved.getRegularPrice());
        first.setNewOfferPrice(saved.getOfferPrice());
        first.setReason("Product added");
        historyRepository.save(first);

        auditService.record(AuditCategory.CLIENT, clientId, saved.getId(),
                "Added product " + saved.getName() + " at " + effective(saved));
        return productMapper.toResponse(saved);
    }

    @Override
    public ProductResponse update(Long id, ProductUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        assertNotArchived(product);
        String name = request.name().trim();
        if (productRepository.existsByClientIdAndNameIgnoreCaseAndIdNot(product.getClientId(), name, id)) {
            throw new ConflictException("This client already has a product with this name");
        }
        checkCategory(product.getClientId(), request.categoryId());

        product.setCategoryId(request.categoryId());
        product.setName(name);
        product.setType(request.type());
        product.setUnit(blankToNull(request.unit()));
        product.setDescription(blankToNull(request.description()));
        Product saved = productRepository.save(product);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(), "Updated product " + saved.getName());
        return productMapper.toResponse(saved);
    }

    @Override
    public ProductResponse changePrice(Long id, PriceChangeRequest request) {
        currentUserService.assertAnyRole(CAN_CHANGE_PRICE);

        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        assertNotArchived(product);
        BigDecimal newRegular = request.regularPrice();
        BigDecimal newOffer = normalizeOffer(newRegular, request.offerPrice());
        BigDecimal oldRegular = product.getRegularPrice();
        BigDecimal oldOffer = product.getOfferPrice();
        if (sameMoney(oldRegular, newRegular) && sameMoney(oldOffer, newOffer)) {
            throw new ValidationException("The price is not changed");
        }
        BigDecimal oldEffective = oldOffer != null ? oldOffer : oldRegular;
        BigDecimal newEffective = newOffer != null ? newOffer : newRegular;
        String reason = request.reason().trim();

        // 1. keep the old price in history
        ProductPriceHistory history = new ProductPriceHistory();
        history.setClientId(product.getClientId());
        history.setProductId(product.getId());
        history.setOldRegularPrice(oldRegular);
        history.setOldOfferPrice(oldOffer);
        history.setNewRegularPrice(newRegular);
        history.setNewOfferPrice(newOffer);
        history.setReason(reason);
        historyRepository.save(history);

        // 2. update the product
        product.setRegularPrice(newRegular);
        product.setOfferPrice(newOffer);
        Product saved = productRepository.save(product);

        // 3. audit, then 4. event (creatives and tasks react to it in Steps 9 and 10)
        auditService.record(AuditCategory.PRICE_CHANGE, saved.getClientId(), saved.getId(),
                saved.getName() + ": price " + oldEffective.toPlainString() + " to " + newEffective.toPlainString()
                        + " (regular " + newRegular.toPlainString() + ", offer "
                        + (newOffer == null ? "none" : newOffer.toPlainString()) + "). Reason: " + reason);
        eventPublisher.publishEvent(new PriceChangedEvent(saved.getId(), saved.getClientId(), saved.getName(),
                oldEffective, newEffective, reason));
        return productMapper.toResponse(saved);
    }

    @Override
    public ProductResponse changeStatus(Long id, ProductStatusRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        EntityStatus status = request.status();
        if (status != EntityStatus.ACTIVE && status != EntityStatus.INACTIVE) {
            throw new ValidationException("Status can only be ACTIVE or INACTIVE. Use /archive to archive");
        }
        EntityStatus old = product.getStatus();
        product.setStatus(status);
        Product saved = productRepository.save(product);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(),
                "Product " + saved.getName() + " status " + old.getLabel() + " to " + status.getLabel());
        return productMapper.toResponse(saved);
    }

    @Override
    public ProductResponse archive(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        assertNotArchived(product);
        product.setStatus(EntityStatus.ARCHIVED);
        Product saved = productRepository.save(product);

        auditService.record(AuditCategory.CLIENT, saved.getClientId(), saved.getId(), "Archived product " + saved.getName());
        return productMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductPriceHistoryResponse> priceHistory(Long id) {
        Product product = findProduct(id);
        clientAccessService.assertCanAccess(product.getClientId());

        return productMapper.toHistoryResponses(historyRepository.findByProductIdOrderByIdDesc(id));
    }

    // ------------------------------------------------------------------ helpers

    /** Offer null or 0 means no offer. An offer cannot be above the regular price. */
    private BigDecimal normalizeOffer(BigDecimal regular, BigDecimal offer) {
        if (offer == null || offer.signum() == 0) {
            return null;
        }
        if (offer.compareTo(regular) > 0) {
            throw new ValidationException("Offer price cannot be above the regular price");
        }
        return offer;
    }

    private boolean sameMoney(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == null && b == null;
        }
        return a.compareTo(b) == 0;
    }

    private String effective(Product product) {
        BigDecimal price = product.getOfferPrice() != null ? product.getOfferPrice() : product.getRegularPrice();
        return price.toPlainString();
    }

    private void assertNotArchived(Product product) {
        if (product.getStatus() == EntityStatus.ARCHIVED) {
            throw new ValidationException("This product is archived. Make it ACTIVE first");
        }
    }

    private void checkCategory(Long clientId, Long categoryId) {
        if (categoryId == null) {
            return;
        }
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ValidationException("Category not found"));
        if (!category.getClientId().equals(clientId)) {
            throw new ValidationException("Category belongs to another client");
        }
    }

    private void checkClientExists(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new NotFoundException("Product not found"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}