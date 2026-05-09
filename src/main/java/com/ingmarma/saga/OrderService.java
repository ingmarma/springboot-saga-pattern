package com.ingmarma.saga;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

@Service
public class OrderService {

    private final ConcurrentHashMap<String, String> orders = new ConcurrentHashMap<>();

    public SagaStep createOrder(String orderId, String product, int quantity) {
        long start = System.currentTimeMillis();
        simulateLatency(50);
        orders.put(orderId, "CREATED");
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("CREATE_ORDER", "SUCCESS", elapsed,
                String.format("Orden %s creada — %s x%d", orderId, product, quantity));
    }

    public SagaStep cancelOrder(String orderId) {
        long start = System.currentTimeMillis();
        simulateLatency(30);
        orders.put(orderId, "CANCELLED");
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("COMPENSATE_ORDER", "COMPENSATED", elapsed,
                String.format("Orden %s cancelada (compensación)", orderId));
    }

    public String getStatus(String orderId) {
        return orders.getOrDefault(orderId, "NOT_FOUND");
    }

    private void simulateLatency(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
