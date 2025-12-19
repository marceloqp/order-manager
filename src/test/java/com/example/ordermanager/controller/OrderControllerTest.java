package com.example.ordermanager.controller;

import com.example.ordermanager.dto.CreateOrderRequest;
import com.example.ordermanager.dto.OrderItemRequest;
import com.example.ordermanager.dto.OrderItemResponse;
import com.example.ordermanager.dto.OrderResponse;
import com.example.ordermanager.model.OrderStatus;
import com.example.ordermanager.service.OrderService;
import com.example.ordermanager.service.OrderService.OrderNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OrderService orderService;

    @Nested
    @DisplayName("POST /api/orders")
    class CreateOrderEndpoint {

        @Test
        @DisplayName("Should create order and return 201")
        void createOrder_Success() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "joao@email.com",
                    List.of(new OrderItemRequest("Notebook", 1, new BigDecimal("3500.00")))
            );

            OrderResponse response = createOrderResponse(1L, "João Silva", "joao@email.com");
            when(orderService.createOrder(any(CreateOrderRequest.class))).thenReturn(response);

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.customerName").value("João Silva"))
                    .andExpect(jsonPath("$.customerEmail").value("joao@email.com"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.totalAmount").value(3500.00));

            verify(orderService).createOrder(any(CreateOrderRequest.class));
        }

        @Test
        @DisplayName("Should return 400 when customer name is blank")
        void createOrder_BlankCustomerName() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "",
                    "joao@email.com",
                    List.of(new OrderItemRequest("Notebook", 1, new BigDecimal("3500.00")))
            );

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.customerName").exists());

            verify(orderService, never()).createOrder(any());
        }

        @Test
        @DisplayName("Should return 400 when email is invalid")
        void createOrder_InvalidEmail() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "invalid-email",
                    List.of(new OrderItemRequest("Notebook", 1, new BigDecimal("3500.00")))
            );

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.customerEmail").exists());
        }

        @Test
        @DisplayName("Should return 400 when items list is empty")
        void createOrder_EmptyItems() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "joao@email.com",
                    List.of()
            );

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.items").exists());
        }

        @Test
        @DisplayName("Should return 400 when item quantity is negative")
        void createOrder_NegativeQuantity() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "joao@email.com",
                    List.of(new OrderItemRequest("Notebook", -1, new BigDecimal("3500.00")))
            );

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Should return 400 when unit price is negative")
        void createOrder_NegativePrice() throws Exception {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "joao@email.com",
                    List.of(new OrderItemRequest("Notebook", 1, new BigDecimal("-100.00")))
            );

            // Act & Assert
            mockMvc.perform(post("/api/orders")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("GET /api/orders")
    class GetAllOrdersEndpoint {

        @Test
        @DisplayName("Should return all orders")
        void getAllOrders_Success() throws Exception {
            // Arrange
            List<OrderResponse> orders = List.of(
                    createOrderResponse(1L, "Customer 1", "c1@email.com"),
                    createOrderResponse(2L, "Customer 2", "c2@email.com")
            );

            when(orderService.getAllOrders()).thenReturn(orders);

            // Act & Assert
            mockMvc.perform(get("/api/orders"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].id").value(1))
                    .andExpect(jsonPath("$[1].id").value(2));
        }

        @Test
        @DisplayName("Should return empty list when no orders")
        void getAllOrders_Empty() throws Exception {
            // Arrange
            when(orderService.getAllOrders()).thenReturn(List.of());

            // Act & Assert
            mockMvc.perform(get("/api/orders"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        @DisplayName("Should filter by status when provided")
        void getAllOrders_FilterByStatus() throws Exception {
            // Arrange
            OrderResponse order = createOrderResponse(1L, "Customer", "c@email.com");
            when(orderService.getOrdersByStatus(OrderStatus.CONFIRMED))
                    .thenReturn(List.of(order));

            // Act & Assert
            mockMvc.perform(get("/api/orders")
                            .param("status", "CONFIRMED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)));

            verify(orderService).getOrdersByStatus(OrderStatus.CONFIRMED);
            verify(orderService, never()).getAllOrders();
        }
    }

    @Nested
    @DisplayName("GET /api/orders/{id}")
    class GetOrderByIdEndpoint {

        @Test
        @DisplayName("Should return order when found")
        void getOrderById_Success() throws Exception {
            // Arrange
            OrderResponse order = createOrderResponse(1L, "João Silva", "joao@email.com");
            when(orderService.getOrderById(1L)).thenReturn(order);

            // Act & Assert
            mockMvc.perform(get("/api/orders/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.customerName").value("João Silva"));
        }

        @Test
        @DisplayName("Should return 404 when order not found")
        void getOrderById_NotFound() throws Exception {
            // Arrange
            when(orderService.getOrderById(99L))
                    .thenThrow(new OrderNotFoundException(99L));

            // Act & Assert
            mockMvc.perform(get("/api/orders/99"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value(containsString("99")));
        }
    }

    @Nested
    @DisplayName("PATCH /api/orders/{id}/status")
    class UpdateOrderStatusEndpoint {

        @Test
        @DisplayName("Should update order status")
        void updateOrderStatus_Success() throws Exception {
            // Arrange
            OrderResponse order = new OrderResponse(
                    1L, "João Silva", "joao@email.com",
                    List.of(new OrderItemResponse(1L, "Notebook", 1, new BigDecimal("3500.00"), new BigDecimal("3500.00"))),
                    OrderStatus.SHIPPED,
                    new BigDecimal("3500.00"),
                    LocalDateTime.now(),
                    LocalDateTime.now()
            );

            when(orderService.updateOrderStatus(eq(1L), eq(OrderStatus.SHIPPED)))
                    .thenReturn(order);

            // Act & Assert
            mockMvc.perform(patch("/api/orders/1/status")
                            .param("status", "SHIPPED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("SHIPPED"));
        }

        @Test
        @DisplayName("Should return 404 when order not found")
        void updateOrderStatus_NotFound() throws Exception {
            // Arrange
            when(orderService.updateOrderStatus(eq(99L), any()))
                    .thenThrow(new OrderNotFoundException(99L));

            // Act & Assert
            mockMvc.perform(patch("/api/orders/99/status")
                            .param("status", "CONFIRMED"))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("DELETE /api/orders/{id}")
    class DeleteOrderEndpoint {

        @Test
        @DisplayName("Should delete order and return 204")
        void deleteOrder_Success() throws Exception {
            // Arrange
            doNothing().when(orderService).deleteOrder(1L);

            // Act & Assert
            mockMvc.perform(delete("/api/orders/1"))
                    .andExpect(status().isNoContent());

            verify(orderService).deleteOrder(1L);
        }

        @Test
        @DisplayName("Should return 404 when order not found")
        void deleteOrder_NotFound() throws Exception {
            // Arrange
            doThrow(new OrderNotFoundException(99L))
                    .when(orderService).deleteOrder(99L);

            // Act & Assert
            mockMvc.perform(delete("/api/orders/99"))
                    .andExpect(status().isNotFound());
        }
    }

    private OrderResponse createOrderResponse(Long id, String customerName, String customerEmail) {
        return new OrderResponse(
                id,
                customerName,
                customerEmail,
                List.of(new OrderItemResponse(1L, "Notebook", 1, new BigDecimal("3500.00"), new BigDecimal("3500.00"))),
                OrderStatus.PENDING,
                new BigDecimal("3500.00"),
                LocalDateTime.now(),
                null
        );
    }
}
