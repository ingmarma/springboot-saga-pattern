package com.ingmarma.saga;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;

@Service
public class PaymentService {

    private final ConcurrentHashMap<String, String> payments = new ConcurrentHashMap<>();
    private boolean simulateFailure = false;

    public SagaStep processPayment(String orderId, double amount) {
        long start = System.currentTimeMillis();
        simulateLatency(100L);

        // Simular fallo de pago cuando se activa
        if (simulateFailure) {
            long elapsed = System.currentTimeMillis() - start;
            return new SagaStep("PROCESS_PAYMENT", "FAILED", elapsed,
                    String.format("Pago RECHAZADO — orderId: %s, monto: $%.2f — gateway timeout",
                            orderId, amount));
        }

        payments.put(orderId, "COMPLETED");
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("PROCESS_PAYMENT", "SUCCESS", elapsed,
                String.format("Pago aprobado — orderId: %s, monto: $%.2f", orderId, amount));
    }

    private void simulateLatency(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public SagaStep refundPayment(String orderId) {
        long start = System.currentTimeMillis();
        simulateLatency(60L);
        payments.put(orderId, "REFUNDED");
        long elapsed = System.currentTimeMillis() - start;
        return new SagaStep("COMPENSATE_PAYMENT", "COMPENSATED", elapsed,
                String.format("Pago reembolsado — orderId: %s", orderId));
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public boolean isSimulateFailure() { return simulateFailure; }
}