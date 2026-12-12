package com.nimbleways.springboilerplate.controllers;

import com.nimbleways.springboilerplate.entities.Order;
import com.nimbleways.springboilerplate.entities.Product;
import com.nimbleways.springboilerplate.repositories.OrderRepository;
import com.nimbleways.springboilerplate.repositories.ProductRepository;
import com.nimbleways.springboilerplate.services.implementations.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.NestedServletException;

import static org.junit.Assert.assertEquals;

// import com.fasterxml.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.mockito.Mockito;

// Specify the controller class you want to test
// This indicates to spring boot to only load UsersController into the context
// Which allows a better performance and needs to do less mocks
@SpringBootTest
@AutoConfigureMockMvc
public class MyControllerIntegrationTests {
        @Autowired
        private MockMvc mockMvc;

        @MockBean
        private NotificationService notificationService;

        @Autowired
        private OrderRepository orderRepository;

        @Autowired
        private ProductRepository productRepository;

        @Test
        public void processOrderShouldReturn() throws Exception {
                List<Product> allProducts = createProducts();
                Set<Product> orderItems = new HashSet<Product>(allProducts);
                Order order = createOrder(orderItems);
                productRepository.saveAll(allProducts);
                order = orderRepository.save(order);
                mockMvc.perform(post("/orders/{orderId}/processOrder", order.getId())
                                .contentType("application/json"))
                                .andExpect(status().isOk());
                Order resultOrder = orderRepository.findById(order.getId()).get();
                assertEquals(resultOrder.getId(), order.getId());
        }

        @Test
        public void normalProductWithStockDecrementsAndNoNotification() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 30, "NORMAL", "USB Cable", null, null, null));

            Order order = orderRepository.save(createOrder(Set.of(product)));

            mockMvc.perform(post("/orders/{orderId}/processOrder", order.getId())
                            .contentType("application/json"))
                    .andExpect(status().isOk());

            Product after = productRepository.findById(product.getId()).orElseThrow();
            Assertions.assertEquals(29, reload(product).getAvailable());
            Mockito.verifyNoInteractions(notificationService);
        }


        @Test
        public void normalProductWithNoStockAndSendsDelayedNotification() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 0, "NORMAL", "USB Dongle", null, null, null)
            );

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Assertions.assertEquals(15, reload(product).getLeadTime());
            Mockito.verify(notificationService).sendDelayNotification(15, "USB Dongle");
        }

        @Test
        public void normalNoStockWithoutLeadTime() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 0, 0, "NORMAL", "Dead Item", null, null, null)
            );

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Mockito.verifyNoInteractions(notificationService);
        }


        @Test
        public void seasonalInSeasonAvailableWtockDecrementsAndNonotification() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 30, "SEASONAL", "Watermelon", null,
                            LocalDate.now().minusDays(2), LocalDate.now().plusDays(58)));

            processOrderContaining(product);

            Assertions.assertEquals(29, reload(product).getAvailable());
            Mockito.verifyNoInteractions(notificationService);
        }

        @Test
        public void seasonalLeadTimeAboveSeasonEndIsUnavailable() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 0, "SEASONAL", "Pumpkin", null,
                            LocalDate.now().minusDays(2), LocalDate.now().plusDays(5)));

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Mockito.verify(notificationService).sendOutOfStockNotification("Pumpkin");
        }

        @Test
        public void seasonalBeforeSeasonStartNotifiesNostockAndKeepsStock() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 30, "SEASONAL", "Grapes", null,
                            LocalDate.now().plusDays(180), LocalDate.now().plusDays(240))
            );

            processOrderContaining(product);

            Assertions.assertEquals(30, reload(product).getAvailable());
            Mockito.verify(notificationService).sendOutOfStockNotification("Grapes");
        }

        @Test
        public void seasonalInSeasonWithNostockSendsDelayNotification() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 5, 0, "SEASONAL", "Cherry", null,
                            LocalDate.now().minusDays(10), LocalDate.now().plusDays(90)));

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Mockito.verify(notificationService).sendDelayNotification(5, "Cherry");
        }


        @Test
        void expirableNotExpiredWithStockDecrementsAndSendsNoNotification() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 15, 30, "EXPIRABLE", "Butter",
                            LocalDate.now().plusDays(26), null, null));

            processOrderContaining(product);

            Assertions.assertEquals(29, reload(product).getAvailable());
            Mockito.verifyNoInteractions(notificationService);
        }

        @Test
        public void expirablePastExpiryDateIsSetUnavailableAndNotifiesExpiration() throws Exception {
            LocalDate expiryDate = LocalDate.now().minusDays(2);
            Product product = productRepository.save(
                    new Product(null, 90, 6, "EXPIRABLE", "Milk", expiryDate, null, null));

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Mockito.verify(notificationService).sendExpirationNotification("Milk", expiryDate);
        }

        @Test
        public void expirableNoStockNotifiesExpirationEvenThoughNotExpired() throws Exception {
            LocalDate expiryDate = LocalDate.now().plusDays(10);
            Product product = productRepository.save(
                    new Product(null, 10, 0, "EXPIRABLE", "Yogurt", expiryDate, null, null));

            processOrderContaining(product);

            Assertions.assertEquals(0, reload(product).getAvailable());
            Mockito.verify(notificationService).sendExpirationNotification("Yogurt", expiryDate);
        }


        @Test
        public void unknownProductTypeIsIgnoredSilently() throws Exception {
            Product product = productRepository.save(
                    new Product(null, 10, 10, "UNKNOWN", "Mystery", null, null, null));

            processOrderContaining(product);

            Assertions.assertEquals(10, reload(product).getAvailable());
            Mockito.verifyNoInteractions(notificationService);
        }


        private void processOrderContaining(Product product) throws Exception {
            Set<Product> items = new HashSet<>();
            items.add(product);
            Order order = orderRepository.save(createOrder(items));

            mockMvc.perform(post("/orders/{orderId}/processOrder", order.getId())
                            .contentType("application/json"))
                    .andExpect(status().isOk());
        }

        private Product reload(Product product) {
        return productRepository.findById(product.getId()).orElseThrow();
    }

        private static Order createOrder(Set<Product> products) {
                Order order = new Order();
                order.setItems(products);
                return order;
        }

        private static List<Product> createProducts() {
                List<Product> products = new ArrayList<>();
                products.add(new Product(null, 15, 30, "NORMAL", "USB Cable", null, null, null));
                products.add(new Product(null, 10, 0, "NORMAL", "USB Dongle", null, null, null));
                products.add(new Product(null, 15, 30, "EXPIRABLE", "Butter", LocalDate.now().plusDays(26), null,
                                null));
                products.add(new Product(null, 90, 6, "EXPIRABLE", "Milk", LocalDate.now().minusDays(2), null, null));
                products.add(new Product(null, 15, 30, "SEASONAL", "Watermelon", null, LocalDate.now().minusDays(2),
                                LocalDate.now().plusDays(58)));
                products.add(new Product(null, 15, 30, "SEASONAL", "Grapes", null, LocalDate.now().plusDays(180),
                                LocalDate.now().plusDays(240)));
                return products;
        }

        @Test
        void nullProductTypeStillThrows() {
            Product product = productRepository.save(
                    new Product(null, 10, 10, null, "No Type", null, null, null));
            Set<Product> items = new HashSet<>();
            items.add(product);
            Order order = orderRepository.save(createOrder(items));

            NestedServletException thrown = Assertions.assertThrows(
                    NestedServletException.class,
                    () -> mockMvc.perform(post("/orders/{orderId}/processOrder", order.getId())
                            .contentType("application/json")));
            Assertions.assertTrue(thrown.getCause() instanceof NullPointerException);
        }

        @Test
        void seasonalWithoutSeasonDatesStillThrows() {
            Product product = productRepository.save(
                    new Product(null, 10, 10, "SEASONAL", "No Dates", null, null, null));
            Set<Product> items = new HashSet<>();
            items.add(product);
            Order order = orderRepository.save(createOrder(items));

            NestedServletException thrown = Assertions.assertThrows(
                    NestedServletException.class,
                    () -> mockMvc.perform(post("/orders/{orderId}/processOrder", order.getId())
                            .contentType("application/json")));
            Assertions.assertTrue(thrown.getCause() instanceof NullPointerException);
        }
}
