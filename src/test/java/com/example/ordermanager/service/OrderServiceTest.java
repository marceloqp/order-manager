package com.example.ordermanager.service;

import com.example.ordermanager.client.ExternalOrderClient;
import com.example.ordermanager.client.ExternalOrderResponse;
import com.example.ordermanager.dto.CreateOrderRequest;
import com.example.ordermanager.dto.OrderItemRequest;
import com.example.ordermanager.dto.OrderResponse;
import com.example.ordermanager.model.Order;
import com.example.ordermanager.model.OrderItem;
import com.example.ordermanager.model.OrderStatus;
import com.example.ordermanager.repository.OrderRepository;
import com.example.ordermanager.service.OrderService.OrderNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ExternalOrderClient externalOrderClient;

    @InjectMocks
    private OrderService orderService;

    @Captor
    private ArgumentCaptor<Order> orderCaptor;

    @Nested
    @DisplayName("createOrder")
    class CreateOrderTests {

        @Test
        @DisplayName("Should create order with calculated total amount")
        void createOrder_Success() {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "João Silva",
                    "joao@email.com",
                    List.of(
                            new OrderItemRequest("Notebook", 2, new BigDecimal("3500.00")),
                            new OrderItemRequest("Mouse", 3, new BigDecimal("150.00"))
                    )
            );

            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setId(1L);
                order.setCreatedAt(LocalDateTime.now());
                return order;
            });

            when(externalOrderClient.forwardOrder(any(Order.class)))
                    .thenReturn(Optional.of(new ExternalOrderResponse("EXT-1", "OK", "Success")));

            // Act
            OrderResponse response = orderService.createOrder(request);

            // Assert
            assertThat(response.id()).isEqualTo(1L);
            assertThat(response.customerName()).isEqualTo("João Silva");
            assertThat(response.customerEmail()).isEqualTo("joao@email.com");
            assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
            assertThat(response.items()).hasSize(2);
            assertThat(response.totalAmount()).isEqualByComparingTo(new BigDecimal("7450.00"));

            verify(orderRepository).save(orderCaptor.capture());
            Order savedOrder = orderCaptor.getValue();
            assertThat(savedOrder.getTotalAmount()).isEqualByComparingTo(new BigDecimal("7450.00"));
        }

        @Test
        @DisplayName("Should forward order to external API after creation")
        void createOrder_ForwardsToExternalApi() {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "Maria Santos",
                    "maria@email.com",
                    List.of(new OrderItemRequest("Teclado", 1, new BigDecimal("250.00")))
            );

            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setId(1L);
                return order;
            });

            when(externalOrderClient.forwardOrder(any(Order.class)))
                    .thenReturn(Optional.of(new ExternalOrderResponse("EXT-123", "RECEIVED", "OK")));

            // Act
            orderService.createOrder(request);

            // Assert
            verify(externalOrderClient).forwardOrder(any(Order.class));
        }

        @Test
        @DisplayName("Should still create order when external API fails")
        void createOrder_ExternalApiFails_StillCreatesOrder() {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "Carlos Lima",
                    "carlos@email.com",
                    List.of(new OrderItemRequest("Monitor", 1, new BigDecimal("1200.00")))
            );

            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setId(1L);
                return order;
            });

            when(externalOrderClient.forwardOrder(any(Order.class)))
                    .thenReturn(Optional.empty());

            // Act
            OrderResponse response = orderService.createOrder(request);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.id()).isEqualTo(1L);
            verify(orderRepository).save(any(Order.class));
        }

        @Test
        @DisplayName("Should calculate correct subtotals for each item")
        void createOrder_CorrectSubtotals() {
            // Arrange
            CreateOrderRequest request = new CreateOrderRequest(
                    "Ana Costa",
                    "ana@email.com",
                    List.of(
                            new OrderItemRequest("Item A", 5, new BigDecimal("100.00")),
                            new OrderItemRequest("Item B", 2, new BigDecimal("50.00"))
                    )
            );

            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
                Order order = invocation.getArgument(0);
                order.setId(1L);
                return order;
            });

            when(externalOrderClient.forwardOrder(any(Order.class)))
                    .thenReturn(Optional.empty());

            // Act
            OrderResponse response = orderService.createOrder(request);

            // Assert
            assertThat(response.items().get(0).subtotal()).isEqualByComparingTo(new BigDecimal("500.00"));
            assertThat(response.items().get(1).subtotal()).isEqualByComparingTo(new BigDecimal("100.00"));
            assertThat(response.totalAmount()).isEqualByComparingTo(new BigDecimal("600.00"));
        }
    }

    @Nested
    @DisplayName("getAllOrders")
    class GetAllOrdersTests {

        @Test
        @DisplayName("Should return all orders")
        void getAllOrders_Success() {
            // Arrange
            List<Order> orders = List.of(
                    createOrder(1L, "Customer 1", "c1@email.com"),
                    createOrder(2L, "Customer 2", "c2@email.com")
            );

            when(orderRepository.findAll()).thenReturn(orders);

            // Act
            List<OrderResponse> result = orderService.getAllOrders();

            // Assert
            assertThat(result).hasSize(2);
            assertThat(result.get(0).customerName()).isEqualTo("Customer 1");
            assertThat(result.get(1).customerName()).isEqualTo("Customer 2");
        }

        @Test
        @DisplayName("Should return empty list when no orders exist")
        void getAllOrders_EmptyList() {
            // Arrange
            when(orderRepository.findAll()).thenReturn(List.of());

            // Act
            List<OrderResponse> result = orderService.getAllOrders();

            // Assert
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("getOrderById")
    class GetOrderByIdTests {

        @Test
        @DisplayName("Should return order when found")
        void getOrderById_Success() {
            // Arrange
            Order order = createOrder(1L, "Test Customer", "test@email.com");
            when(orderRepository.findById(1L)).thenReturn(Optional.of(order));

            // Act
            OrderResponse result = orderService.getOrderById(1L);

            // Assert
            assertThat(result.id()).isEqualTo(1L);
            assertThat(result.customerName()).isEqualTo("Test Customer");
        }

        @Test
        @DisplayName("Should throw exception when order not found")
        void getOrderById_NotFound() {
            // Arrange
            when(orderRepository.findById(99L)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> orderService.getOrderById(99L))
                    .isInstanceOf(OrderNotFoundException.class)
                    .hasMessageContaining("99");
        }
    }

    @Nested
    @DisplayName("getOrdersByStatus")
    class GetOrdersByStatusTests {

        @Test
        @DisplayName("Should return orders with specified status")
        void getOrdersByStatus_Success() {
            // Arrange
            Order order = createOrder(1L, "Customer", "c@email.com");
            order.setStatus(OrderStatus.CONFIRMED);

            when(orderRepository.findByStatus(OrderStatus.CONFIRMED))
                    .thenReturn(List.of(order));

            // Act
            List<OrderResponse> result = orderService.getOrdersByStatus(OrderStatus.CONFIRMED);

            // Assert
            assertThat(result).hasSize(1);
            assertThat(result.get(0).status()).isEqualTo(OrderStatus.CONFIRMED);
        }
    }

    @Nested
    @DisplayName("updateOrderStatus")
    class UpdateOrderStatusTests {

        @Test
        @DisplayName("Should update order status")
        void updateOrderStatus_Success() {
            // Arrange
            Order order = createOrder(1L, "Customer", "c@email.com");
            order.setStatus(OrderStatus.PENDING);

            when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
            when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // Act
            OrderResponse result = orderService.updateOrderStatus(1L, OrderStatus.CONFIRMED);

            // Assert
            assertThat(result.status()).isEqualTo(OrderStatus.CONFIRMED);
            verify(orderRepository).save(orderCaptor.capture());
            assertThat(orderCaptor.getValue().getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("Should throw exception when order not found")
        void updateOrderStatus_NotFound() {
            // Arrange
            when(orderRepository.findById(99L)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> orderService.updateOrderStatus(99L, OrderStatus.SHIPPED))
                    .isInstanceOf(OrderNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("deleteOrder")
    class DeleteOrderTests {

        @Test
        @DisplayName("Should delete order when exists")
        void deleteOrder_Success() {
            // Arrange
            when(orderRepository.existsById(1L)).thenReturn(true);

            // Act
            orderService.deleteOrder(1L);

            // Assert
            verify(orderRepository).deleteById(1L);
        }

        @Test
        @DisplayName("Should throw exception when order not found")
        void deleteOrder_NotFound() {
            // Arrange
            when(orderRepository.existsById(99L)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> orderService.deleteOrder(99L))
                    .isInstanceOf(OrderNotFoundException.class);

            verify(orderRepository, never()).deleteById(any());
        }
    }

    private Order createOrder(Long id, String customerName, String customerEmail) {
        Order order = new Order();
        order.setId(id);
        order.setCustomerName(customerName);
        order.setCustomerEmail(customerEmail);
        order.setStatus(OrderStatus.PENDING);
        order.setCreatedAt(LocalDateTime.now());

        OrderItem item = new OrderItem();
        item.setId(1L);
        item.setProductName("Test Product");
        item.setQuantity(1);
        item.setUnitPrice(new BigDecimal("100.00"));
        order.addItem(item);
        order.calculateTotalAmount();

        return order;
    }
}
