package com.example.it211ss11bt3.service;

import com.example.it211ss11bt3.model.CartItem;
import com.example.it211ss11bt3.model.Product;
import com.example.it211ss11bt3.model.ShoppingCart;
import com.example.it211ss11bt3.repository.CartRepository;
import com.example.it211ss11bt3.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ShoppingCartService {
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;

    @Transactional
    public void addProductToCart(Long userId, Long productId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));

        if (product.getStockQuantity() < quantity) {
            throw new IllegalArgumentException("Insufficient stock");
        }

        ShoppingCart cart = cartRepository.findById(userId)
                .orElseGet(() -> {
                    ShoppingCart newCart = new ShoppingCart();
                    newCart.setUserId(userId);
                    return newCart;
                });

        Optional<CartItem> existingItem = cart.getItems().stream()
                .filter(item -> item.getProduct().getId().equals(productId))
                .findFirst();

        if (existingItem.isPresent()) {
            CartItem item = existingItem.get();
            int newQuantity = item.getQuantity() + quantity;
            if (product.getStockQuantity() < newQuantity) {
                throw new IllegalArgumentException("Insufficient stock for total quantity");
            }
            item.setQuantity(newQuantity);
            item.setPrice(product.getPrice());
        } else {
            CartItem newItem = new CartItem();
            newItem.setProduct(product);
            newItem.setQuantity(quantity);
            newItem.setPrice(product.getPrice());
            cart.getItems().add(newItem);
        }

        updateTotalPrice(cart);
        cartRepository.save(cart);
    }

    @Transactional
    public void updateProductQuantity(Long userId, Long productId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }

        ShoppingCart cart = cartRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Cart not found"));

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));

        if (product.getStockQuantity() < quantity) {
            throw new IllegalArgumentException("Insufficient stock");
        }

        CartItem item = cart.getItems().stream()
                .filter(i -> i.getProduct().getId().equals(productId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product not in cart"));

        item.setQuantity(quantity);
        item.setPrice(product.getPrice());
        
        updateTotalPrice(cart);
        cartRepository.save(cart);
    }

    @Transactional
    public void removeProductFromCart(Long userId, Long productId) {
        ShoppingCart cart = cartRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Cart not found"));

        boolean removed = cart.getItems().removeIf(item -> item.getProduct().getId().equals(productId));
        
        if (!removed) {
            throw new IllegalArgumentException("Product not in cart");
        }

        updateTotalPrice(cart);
        cartRepository.save(cart);
    }

    private void updateTotalPrice(ShoppingCart cart) {
        double total = cart.getItems().stream()
                .mapToDouble(item -> {
                    // Always use current price from product repository for all items? 
                    // The requirement says "Giá của sản phẩm trong giỏ phải luôn được tính dựa trên giá hiện hành của sản phẩm"
                    // This implies we might need to refresh all prices in the cart.
                    Product p = productRepository.findById(item.getProduct().getId()).orElse(null);
                    if (p != null) {
                        item.setPrice(p.getPrice());
                    }
                    return item.getPrice() * item.getQuantity();
                })
                .sum();
        cart.setTotalPrice(total);
    }
}
