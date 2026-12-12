package com.nimbleways.springboilerplate.entities;

import java.util.Arrays;
import java.util.Optional;

public enum ProductType {
    NORMAL, SEASONAL, EXPIRABLE;

    public static Optional<ProductType> from(String type) {
        return Arrays.stream(values())
                .filter(candidate -> type.equals(candidate.name()))
                .findFirst();
    }
}