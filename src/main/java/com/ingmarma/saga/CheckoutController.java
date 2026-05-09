package com.ingmarma.saga;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/checkout")
public class CheckoutController {

    private final CheckoutOrchestrator orchestrator;
    private final PaymentService paymentService;
    private final StockService stockService;
    private final OrderService orderService;

    public CheckoutController(CheckoutOrchestrator orchestrator,
                               PaymentService paymentService,
                               StockService stockService,
                               OrderService orderService) {
        this.orchestrator = orchestrator;
        this.paymentService = paymentService;
        this.stockService = stockService;
        this.orderService = orderService;
    }

    // Checkout SIN Saga — demuestra el problema
    @PostMapping("/without-saga")
    public SagaResult checkoutWithoutSaga(
            @RequestParam String orderId,
            @RequestParam(defaultValue = "Laptop") String product,
            @RequestParam(defaultValue = "1") int quantity,
            @RequestParam(defaultValue = "999.99") double amount) {
        return orchestrator.checkoutWithoutSaga(orderId, product, quantity, amount);
    }

    // Checkout CON Saga — demuestra la solución
    @PostMapping("/with-saga")
    public SagaResult checkoutWithSaga(
            @RequestParam String orderId,
            @RequestParam(defaultValue = "Laptop") String product,
            @RequestParam(defaultValue = "1") int quantity,
            @RequestParam(defaultValue = "999.99") double amount) {
        return orchestrator.checkoutWithSaga(orderId, product, quantity, amount);
    }

    // Activar/desactivar fallo de pago
    @PostMapping("/simulate-failure")
    public Map<String, Object> toggleFailure(@RequestParam boolean enabled) {
        paymentService.setSimulateFailure(enabled);
        return Map.of(
            "paymentFailureSimulation", enabled,
            "message", enabled ? "El próximo pago va a FALLAR" : "Pagos funcionando normalmente"
        );
    }

    // Ver estado del sistema
    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
            "availableStock", stockService.getAvailableStock(),
            "paymentFailureEnabled", paymentService.isSimulateFailure()
        );
    }
}