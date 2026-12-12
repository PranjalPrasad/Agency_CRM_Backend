package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.PriceChangeRequest;
import com.DM.CRM.entity.Product;
import com.DM.CRM.entity.ProductPriceHistory;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.event.PriceChangedEvent;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ProductMapper;
import com.DM.CRM.repository.ProductPriceHistoryRepository;
import com.DM.CRM.repository.ProductRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The first link of the price change chain: save the old price in history, update the product, write the audit line,
 * then publish PriceChangedEvent (the listener of Step 9 marks the creatives Outdated, Step 10 creates the tasks).
 * Nothing is saved when the price did not change, the offer is above the regular price, or the client is not allowed.
 */
@ExtendWith(MockitoExtension.class)
class ProductPriceChangeChainTest {

    private static final Long CLIENT_ID = 10L;
    private static final Long PRODUCT_ID = 7L;

    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductPriceHistoryRepository historyRepository;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private ClientAccessService clientAccessService;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private AuditService auditService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ProductServiceImpl productService;

    private static Product product(String regular, String offer) {
        Product product = new Product();
        ReflectionTestUtils.setField(product, "id", PRODUCT_ID);
        product.setClientId(CLIENT_ID);
        product.setName("Kanjivaram Silk Saree");
        product.setRegularPrice(new BigDecimal(regular));
        product.setOfferPrice(offer == null ? null : new BigDecimal(offer));
        product.setStatus(EntityStatus.ACTIVE);
        return product;
    }

    @Test
    void priceChangeKeepsHistoryUpdatesProductAuditsAndPublishesTheEventInThatOrder() {
        Product product = product("4999", "3999");
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).then(returnsFirstArg());

        productService.changePrice(PRODUCT_ID, new PriceChangeRequest(new BigDecimal("4999"), new BigDecimal("4499"), "Festival price"));

        ArgumentCaptor<ProductPriceHistory> history = ArgumentCaptor.forClass(ProductPriceHistory.class);
        ArgumentCaptor<PriceChangedEvent> event = ArgumentCaptor.forClass(PriceChangedEvent.class);
        InOrder order = inOrder(historyRepository, productRepository, auditService, eventPublisher);
        order.verify(historyRepository).save(history.capture());
        order.verify(productRepository).save(product);
        order.verify(auditService).record(eq(AuditCategory.PRICE_CHANGE), eq(CLIENT_ID), eq(PRODUCT_ID), any());
        order.verify(eventPublisher).publishEvent(event.capture());

        assertThat(history.getValue().getOldOfferPrice()).isEqualByComparingTo("3999");
        assertThat(history.getValue().getNewOfferPrice()).isEqualByComparingTo("4499");
        assertThat(history.getValue().getReason()).isEqualTo("Festival price");
        assertThat(product.getOfferPrice()).isEqualByComparingTo("4499");

        assertThat(event.getValue().productId()).isEqualTo(PRODUCT_ID);
        assertThat(event.getValue().clientId()).isEqualTo(CLIENT_ID);
        assertThat(event.getValue().oldPrice()).isEqualByComparingTo("3999");
        assertThat(event.getValue().newPrice()).isEqualByComparingTo("4499");
    }

    @Test
    void whenThereIsNoOfferThePriceInTheEventIsTheRegularPrice() {
        Product product = product("4999", null);
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).then(returnsFirstArg());

        productService.changePrice(PRODUCT_ID, new PriceChangeRequest(new BigDecimal("5499"), null, "Cost went up"));

        ArgumentCaptor<PriceChangedEvent> event = ArgumentCaptor.forClass(PriceChangedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().oldPrice()).isEqualByComparingTo("4999");
        assertThat(event.getValue().newPrice()).isEqualByComparingTo("5499");
    }

    @Test
    void anUnchangedPriceIsRefusedAndNothingHappens() {
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product("4999", "3999")));

        assertThatThrownBy(() -> productService.changePrice(PRODUCT_ID,
                new PriceChangeRequest(new BigDecimal("4999.00"), new BigDecimal("3999.00"), "Same")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("not changed");

        verifyNoInteractions(historyRepository, auditService, eventPublisher);
        verify(productRepository, never()).save(any());
    }

    @Test
    void anOfferAboveTheRegularPriceIsRefused() {
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product("4999", "3999")));

        assertThatThrownBy(() -> productService.changePrice(PRODUCT_ID,
                new PriceChangeRequest(new BigDecimal("4999"), new BigDecimal("5500"), "Oops")))
                .isInstanceOf(ValidationException.class);

        verifyNoInteractions(historyRepository, auditService, eventPublisher);
    }

    @Test
    void anArchivedProductCannotChangePrice() {
        Product archived = product("4999", null);
        archived.setStatus(EntityStatus.ARCHIVED);
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> productService.changePrice(PRODUCT_ID,
                new PriceChangeRequest(new BigDecimal("5999"), null, "x")))
                .isInstanceOf(ValidationException.class);

        verifyNoInteractions(historyRepository, eventPublisher);
    }

    @Test
    void anotherClientsProductIsRefused() {
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product("4999", null)));
        doThrow(new ForbiddenException("no access")).when(clientAccessService).assertCanAccess(CLIENT_ID);

        assertThatThrownBy(() -> productService.changePrice(PRODUCT_ID,
                new PriceChangeRequest(new BigDecimal("5999"), null, "x")))
                .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(historyRepository, auditService, eventPublisher);
    }

    @Test
    void anUnknownProductIsNotFound() {
        when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.changePrice(PRODUCT_ID,
                new PriceChangeRequest(new BigDecimal("5999"), null, "x")))
                .isInstanceOf(NotFoundException.class);
    }
}
