package com.nimbleways.springboilerplate.services.implementations;

import java.time.LocalDate;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.nimbleways.springboilerplate.entities.Order;
import com.nimbleways.springboilerplate.entities.Product;
import com.nimbleways.springboilerplate.repositories.ProductRepository;

import com.nimbleways.springboilerplate.entities.ProductType;

@Service
public class ProcessOrderService {

    private static final String NORMAL = "NORMAL";
    private static final String SEASONAL = "SEASONAL";
    private static final String EXPIRABLE = "EXPIRABLE";


    private final ProductRepository productRepository;
    private final ProductService productService;

    public ProcessOrderService(ProductRepository productRepository,
                               ProductService productService) {
        this.productRepository = productRepository;
        this.productService = productService;
    }

    public void processOrder(Order order) {
        for (Product product : order.getItems()) {
            processProduct(product);
        }
    }

    private void processProduct(Product product) {
        ProductType.from(product.getType()).ifPresent(type -> {
            switch (type) {
                case NORMAL -> processNormalProduct(product);
                case SEASONAL -> processSeasonalProduct(product);
                case EXPIRABLE -> processExpirableProduct(product);
            }
        });
    }

    private void processNormalProduct(Product product) {
        if (isInStock(product)) {
            decrementStock(product);
        } else if (product.getLeadTime() > 0) {
            productService.notifyDelay(product.getLeadTime(), product);
        }
    }

    private void processSeasonalProduct(Product product) {
        if (isWithinSeason(product) && isInStock(product)) {
            decrementStock(product);
        } else {
            productService.handleSeasonalProduct(product);
        }
    }

    private void processExpirableProduct(Product product) {
        if (isInStock(product) && isNotExpired(product)) {
            decrementStock(product);
        } else {
            productService.handleExpiredProduct(product);
        }
    }

    private boolean isInStock(Product product) {
        return product.getAvailable() > 0;
    }

    private boolean isWithinSeason(Product product) {
        LocalDate today = LocalDate.now();
        return today.isAfter(product.getSeasonStartDate())
                && today.isBefore(product.getSeasonEndDate());
    }

    private boolean isNotExpired(Product product) {
        return product.getExpiryDate().isAfter(LocalDate.now());
    }

    private void decrementStock(Product product) {
        product.setAvailable(product.getAvailable() - 1);
        productRepository.save(product);
    }

}