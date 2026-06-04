package com.example.it211ss11bt3.service;

import com.example.it211ss11bt3.model.CartItem;
import com.example.it211ss11bt3.model.Product;
import com.example.it211ss11bt3.model.ShoppingCart;
import com.example.it211ss11bt3.repository.CartRepository;
import com.example.it211ss11bt3.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShoppingCartServiceTest {

    @Mock
    private CartRepository cartRepository;

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private ShoppingCartService shoppingCartService;

    private Product product;
    private ShoppingCart cart;
    private Long userId = 1L;
    private Long productId = 100L;

    @BeforeEach
    void setUp() {
        product = new Product(productId, "Product X", 10.0, 10);
        cart = new ShoppingCart();
        cart.setUserId(userId);
        cart.setItems(new ArrayList<>());
    }

    @Test
    @DisplayName("Add product to cart - Success (Happy Path)")
    void addProductToCart_Success() {
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));

        shoppingCartService.addProductToCart(userId, productId, 2);

        ArgumentCaptor<ShoppingCart> cartCaptor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(cartRepository).save(cartCaptor.capture());
        ShoppingCart savedCart = cartCaptor.getValue();

        assertEquals(1, savedCart.getItems().size());
        assertEquals(2, savedCart.getItems().get(0).getQuantity());
        assertEquals(20.0, savedCart.getTotalPrice());
    }

    @Test
    @DisplayName("Add product to cart - New Cart (Happy Path)")
    void addProductToCart_NewCart() {
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        when(cartRepository.findById(userId)).thenReturn(Optional.empty());

        shoppingCartService.addProductToCart(userId, productId, 3);

        ArgumentCaptor<ShoppingCart> cartCaptor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(cartRepository).save(cartCaptor.capture());
        ShoppingCart savedCart = cartCaptor.getValue();

        assertEquals(userId, savedCart.getUserId());
        assertEquals(1, savedCart.getItems().size());
        assertEquals(3, savedCart.getItems().get(0).getQuantity());
    }

    @Test
    @DisplayName("Add product to cart - Insufficient Stock (Unhappy Path)")
    void addProductToCart_InsufficientStock() {
        product.setStockQuantity(5);
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        Exception exception = assertThrows(IllegalArgumentException.class, () -> {
            shoppingCartService.addProductToCart(userId, productId, 10);
        });

        assertEquals("Insufficient stock", exception.getMessage());
        verify(cartRepository, never()).save(any());
    }

    @Test
    @DisplayName("Add product to cart - Invalid Quantity (Unhappy Path)")
    void addProductToCart_InvalidQuantity() {
        Exception exception = assertThrows(IllegalArgumentException.class, () -> {
            shoppingCartService.addProductToCart(userId, productId, 0);
        });

        assertEquals("Quantity must be positive", exception.getMessage());
    }

    @Test
    @DisplayName("Update quantity - Success (Happy Path)")
    void updateProductQuantity_Success() {
        CartItem item = new CartItem(null, product, 2, 10.0);
        cart.getItems().add(item);

        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        shoppingCartService.updateProductQuantity(userId, productId, 5);

        ArgumentCaptor<ShoppingCart> cartCaptor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(cartRepository).save(cartCaptor.capture());
        assertEquals(5, cartCaptor.getValue().getItems().get(0).getQuantity());
        assertEquals(50.0, cartCaptor.getValue().getTotalPrice());
    }

    @Test
    @DisplayName("Update quantity - Stock reduced by another user (Part 1 Scenario)")
    void updateProductQuantity_StockReducedByOthers() {
        // Scenario: A has 5 in cart. Initially stock was 10.
        // B buys 3, stock becomes 7.
        // A wants to update to 8. Should fail.
        CartItem item = new CartItem(null, product, 5, 10.0);
        cart.getItems().add(item);
        
        product.setStockQuantity(7); // Reduced stock

        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        Exception exception = assertThrows(IllegalArgumentException.class, () -> {
            shoppingCartService.updateProductQuantity(userId, productId, 8);
        });

        assertEquals("Insufficient stock", exception.getMessage());
    }

    @Test
    @DisplayName("Remove product - Success (Happy Path)")
    void removeProductFromCart_Success() {
        CartItem item = new CartItem(null, product, 2, 10.0);
        cart.getItems().add(item);
        cart.setTotalPrice(20.0);

        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));
        // Need this for updateTotalPrice
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        shoppingCartService.removeProductFromCart(userId, productId);

        verify(cartRepository).save(cart);
        assertTrue(cart.getItems().isEmpty());
        assertEquals(0.0, cart.getTotalPrice());
    }

    @Test
    @DisplayName("Remove product - Product deleted from system (Edge Case)")
    void removeProductFromCart_ProductDeletedFromSystem() {
        CartItem item = new CartItem(null, product, 2, 10.0);
        cart.getItems().add(item);

        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));
        // ProductRepository returns empty because product is deleted
        when(productRepository.findById(productId)).thenReturn(Optional.empty());

        shoppingCartService.removeProductFromCart(userId, productId);

        verify(cartRepository).save(cart);
        assertTrue(cart.getItems().isEmpty());
    }

    @Test
    @DisplayName("Add product - Product not found")
    void addProductToCart_ProductNotFound() {
        when(productRepository.findById(productId)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> {
            shoppingCartService.addProductToCart(userId, productId, 1);
        });
    }

    @Test
    @DisplayName("Update price to current price - Requirement Check")
    void updateTotalPrice_UsesCurrentPrice() {
        CartItem item = new CartItem(null, product, 2, 10.0); // Old price 10
        cart.getItems().add(item);
        
        product.setPrice(15.0); // New price 15

        when(cartRepository.findById(userId)).thenReturn(Optional.of(cart));
        when(productRepository.findById(productId)).thenReturn(Optional.of(product));

        shoppingCartService.updateProductQuantity(userId, productId, 2);

        assertEquals(30.0, cart.getTotalPrice()); // 2 * 15.0
        assertEquals(15.0, cart.getItems().get(0).getPrice());
    }
}
