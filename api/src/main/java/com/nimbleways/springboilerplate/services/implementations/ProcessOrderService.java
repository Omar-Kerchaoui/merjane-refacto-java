package com.nimbleways.springboilerplate.services.implementations;

import java.time.LocalDate;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.nimbleways.springboilerplate.entities.Order;
import com.nimbleways.springboilerplate.entities.Product;
import com.nimbleways.springboilerplate.repositories.ProductRepository;

@Service
public class ProcessOrderService {

    private final ProductRepository productRepository;
    private final ProductService productService;

    public ProcessOrderService(ProductRepository productRepository,
                                  ProductService productService) {
        this.productRepository = productRepository;
        this.productService = productService;
    }

    public void processOrder(Order order) {
        Set<Product> products = order.getItems();
        for (Product product : products) {
            if (product.getType().equals("NORMAL")) {
                if (product.getAvailable() > 0) {
                    product.setAvailable(product.getAvailable() - 1);
                    productRepository.save(product);
                } else {
                    int leadTime = product.getLeadTime();
                    if (leadTime > 0) {
                        productService.notifyDelay(leadTime, product);
                    }
                }
            } else if (product.getType().equals("SEASONAL")) {
                if ((LocalDate.now().isAfter(product.getSeasonStartDate())
                        && LocalDate.now().isBefore(product.getSeasonEndDate())
                        && product.getAvailable() > 0)) {
                    product.setAvailable(product.getAvailable() - 1);
                    productRepository.save(product);
                } else {
                    productService.handleSeasonalProduct(product);
                }
            } else if (product.getType().equals("EXPIRABLE")) {
                if (product.getAvailable() > 0 &&
                        product.getExpiryDate().isAfter(LocalDate.now())) {
                    product.setAvailable(product.getAvailable() - 1);
                    productRepository.save(product);
                } else {
                    productService.handleExpiredProduct(product);
                }
            }
        }
    }
}