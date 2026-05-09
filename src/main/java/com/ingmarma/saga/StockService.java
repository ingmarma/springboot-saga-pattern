package com.ingmarma.saga;

import org.springframework.stereotype.Service;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class StockService {

    private final AtomicInteger availableStock = new AtomicInteger(100);
    private final ConcurrentHashMap<String, Integer> reservations = new ConcurrentHashMap<>();

    public SagaStep reserveStock(String orderId, int quantity) {
        long start = System.currentTimeMillis();
        simulateLatency(80);

        if (availableStock.get() < quantity) {
            long elapsed = System.currentTimeMillis() - start;
            return new SagaStep("RESERVE_STOCK", "FAILED", elapsed,
                    String.format("Stock insuficiente — disponible: %d, solicitado: %d",
                            availableStock.get(), quantity));
        }

        availableStock.addAndGet(-quantity);
        reservations.put(orderId, quantity);
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("RESERVE_STOCK", "SUCCESS", elapsed,
                String.format("Stock reservado: %d unidades — disponible: %d",
                        quantity, availableStock.get()));
    }

    private void simulateLatency(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public SagaStep releaseStock(String orderId) {
        long start = System.currentTimeMillis();
        simulateLatency(40);

        Integer quantity = reservations.remove(orderId);
        if (quantity != null) {
            availableStock.addAndGet(quantity);
        }
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("COMPENSATE_STOCK", "COMPENSATED", elapsed,
                String.format("Stock liberado: %d unidades — disponible: %d",
                        quantity != null ? quantity : 0, availableStock.get()));
    }

    public int getAvailableStock() { return availableStock.get(); }
}
