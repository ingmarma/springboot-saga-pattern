package com.ingmarma.saga;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CheckoutOrchestrator {

    private final OrderService orderService;
    private final StockService stockService;
    private final PaymentService paymentService;

    public CheckoutOrchestrator(OrderService orderService,
                                 StockService stockService,
                                 PaymentService paymentService) {
        this.orderService = orderService;
        this.stockService = stockService;
        this.paymentService = paymentService;
    }

    // Saga SIN compensación — el problema
    public SagaResult checkoutWithoutSaga(String orderId, String product,
                                           int quantity, double amount) {
        long start = System.currentTimeMillis();
        List<SagaStep> steps = new ArrayList<>();

        // Step 1 — Crear orden
        SagaStep orderStep = orderService.createOrder(orderId, product, quantity);
        steps.add(orderStep);

        // Step 2 — Reservar stock
        SagaStep stockStep = stockService.reserveStock(orderId, quantity);
        steps.add(stockStep);
        if (stockStep.status().equals("FAILED")) {
            // Orden creada pero stock no reservado — estado inconsistente
            long elapsed = System.currentTimeMillis() - start;
            return new SagaResult(orderId, "FAILED_NO_COMPENSATION", elapsed,
                    steps.size(), 0, steps);
        }

        // Step 3 — Procesar pago
        SagaStep paymentStep = paymentService.processPayment(orderId, amount);
        steps.add(paymentStep);
        if (paymentStep.status().equals("FAILED")) {
            // PROBLEMA: orden creada + stock reservado + pago falló
            // Sin compensación: el stock NUNCA se libera
            long elapsed = System.currentTimeMillis() - start;
            return new SagaResult(orderId, "FAILED_STOCK_LEAKED", elapsed,
                    steps.size(), 0, steps);
        }

        long elapsed = System.currentTimeMillis() - start;
        return new SagaResult(orderId, "COMPLETED", elapsed,
                steps.size(), 0, steps);
    }

    // Saga CON compensación — la solución (Orquestación)
    public SagaResult checkoutWithSaga(String orderId, String product,
                                        int quantity, double amount) {
        long start = System.currentTimeMillis();
        List<SagaStep> steps = new ArrayList<>();
        int compensated = 0;

        // Step 1 — Crear orden
        SagaStep orderStep = orderService.createOrder(orderId, product, quantity);
        steps.add(orderStep);

        // Step 2 — Reservar stock
        SagaStep stockStep = stockService.reserveStock(orderId, quantity);
        steps.add(stockStep);
        if (stockStep.status().equals("FAILED")) {
            // Compensar: cancelar orden
            SagaStep compensateOrder = orderService.cancelOrder(orderId);
            steps.add(compensateOrder);
            compensated++;
            long elapsed = System.currentTimeMillis() - start;
            return new SagaResult(orderId, "ROLLED_BACK", elapsed,
                    steps.size(), compensated, steps);
        }

        // Step 3 — Procesar pago
        SagaStep paymentStep = paymentService.processPayment(orderId, amount);
        steps.add(paymentStep);
        if (paymentStep.status().equals("FAILED")) {
            // Compensar: liberar stock + cancelar orden
            SagaStep compensateStock = stockService.releaseStock(orderId);
            steps.add(compensateStock);
            compensated++;

            SagaStep compensateOrder = orderService.cancelOrder(orderId);
            steps.add(compensateOrder);
            compensated++;

            long elapsed = System.currentTimeMillis() - start;
            return new SagaResult(orderId, "ROLLED_BACK", elapsed,
                    steps.size(), compensated, steps);
        }

        long elapsed = System.currentTimeMillis() - start;
        return new SagaResult(orderId, "COMPLETED", elapsed,
                steps.size(), 0, steps);
    }
}