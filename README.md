# Spring Boot Saga Pattern — Orquestación con Compensación

Demostración real del Saga Pattern en un flujo de checkout con 3 servicios.
Sin Saga: stock perdido para siempre. Con Saga: compensación automática.

---

## El problema que resuelve Saga

Un cliente hace un checkout. Internamente pasan 3 cosas:

```
1. OrderService    → Crear orden         ✅
2. StockService    → Reservar stock      ✅
3. PaymentService  → Procesar pago       ❌ FALLA
```

**Sin Saga:** la orden quedó creada, el stock quedó reservado, pero el pago falló.
Resultado: 3 unidades de stock que nadie puede comprar — inventario fantasma.

**Con Saga:** cuando el pago falla, el orquestador ejecuta compensaciones en orden inverso:

```
3. PaymentService  → Pago falló          ❌
4. StockService    → Liberar stock       ✅ COMPENSADO
5. OrderService    → Cancelar orden      ✅ COMPENSADO
```

Resultado: stock liberado, orden cancelada, sistema consistente.

---

## Resultados medidos

| Escenario | Status | Stock | Compensaciones |
|---|---|---|---|
| Checkout exitoso (Con Saga) | **COMPLETED** | 98 ✅ | 0 |
| Pago falla (Sin Saga) | **FAILED_STOCK_LEAKED** | 95 ❌ | 0 — stock perdido |
| Pago falla (Con Saga) | **ROLLED_BACK** | 95 ✅ | 2 — stock + orden |

**Sin Saga: 3 unidades de stock perdidas para siempre.**
**Con Saga: 5 unidades reservadas y liberadas automáticamente.**

En producción con miles de transacciones por hora, las unidades fantasma
se acumulan y generan pérdida de ventas real.

---

## Orquestación vs Coreografía

Este proyecto implementa **Orquestación** — un servicio central
(`CheckoutOrchestrator`) coordina el flujo completo y ejecuta las
compensaciones cuando algo falla.

| Criterio | Orquestación | Coreografía |
|---|---|---|
| Control del flujo | Centralizado en el orquestador | Distribuido en cada servicio |
| Visibilidad | Fácil de seguir y debuggear | Difícil de rastrear |
| Acoplamiento | Orquestador conoce todos los servicios | Servicios independientes |
| Complejidad | Lógica concentrada | Eventos distribuidos |
| Cuándo usar | Flujos con orden estricto | Flujos desacoplados |

**Regla práctica:** si los pasos deben ejecutarse en orden y las compensaciones
son críticas — orquestación. Si los servicios pueden reaccionar independientemente
a eventos — coreografía.

---

## Arquitectura del proyecto

```
CheckoutOrchestrator (Coordinador)
    │
    ├── Step 1 → OrderService.createOrder()
    │              ↳ compensación: cancelOrder()
    │
    ├── Step 2 → StockService.reserveStock()
    │              ↳ compensación: releaseStock()
    │
    └── Step 3 → PaymentService.processPayment()
                   ↳ compensación: refundPayment()

Si Step N falla → compensar Step N-1, N-2, ... Step 1
```

---

## Los 3 servicios

### OrderService
```java
// Acción
public SagaStep createOrder(String orderId, String product, int quantity)

// Compensación
public SagaStep cancelOrder(String orderId)
```

### StockService
```java
// Acción — verifica disponibilidad y reserva
public SagaStep reserveStock(String orderId, int quantity)

// Compensación — libera las unidades reservadas
public SagaStep releaseStock(String orderId)
```

### PaymentService
```java
// Acción — procesa el cobro
public SagaStep processPayment(String orderId, double amount)

// Compensación — reembolsa el cobro
public SagaStep refundPayment(String orderId)
```

---

## El orquestador — la pieza clave

```java
// Con Saga — compensación automática
public SagaResult checkoutWithSaga(String orderId, ...) {
    // Step 1 — Crear orden
    SagaStep orderStep = orderService.createOrder(orderId, product, quantity);

    // Step 2 — Reservar stock
    SagaStep stockStep = stockService.reserveStock(orderId, quantity);
    if (stockStep.status().equals("FAILED")) {
        orderService.cancelOrder(orderId);     // compensar step 1
        return new SagaResult("ROLLED_BACK");
    }

    // Step 3 — Procesar pago
    SagaStep paymentStep = paymentService.processPayment(orderId, amount);
    if (paymentStep.status().equals("FAILED")) {
        stockService.releaseStock(orderId);    // compensar step 2
        orderService.cancelOrder(orderId);     // compensar step 1
        return new SagaResult("ROLLED_BACK");
    }

    return new SagaResult("COMPLETED");
}
```

La clave es que cada compensación se ejecuta en **orden inverso** —
primero se libera el stock, después se cancela la orden.

---

## Cuándo usar Saga Pattern

✅ Transacciones que involucran múltiples servicios (checkout, reservas)
✅ Operaciones donde cada paso tiene una compensación definida
✅ Sistemas donde la consistencia eventual es aceptable
✅ Flujos donde el rollback manual no es viable a escala

❌ Operaciones dentro de un solo servicio — usá `@Transactional`
❌ Flujos donde la consistencia inmediata es obligatoria (transferencias bancarias ACID)
❌ Sistemas con pocos servicios donde la complejidad no se justifica

---

## Cómo reproducirlo

```bash
git clone https://github.com/ingmarma/springboot-saga-pattern.git
cd springboot-saga-pattern
mvn clean package -q
mvn spring-boot:run
```

En otra terminal:

```bash
# 1. Checkout exitoso
curl -X POST "http://localhost:8082/api/checkout/with-saga?orderId=ORD-001&product=Laptop&quantity=2&amount=999.99"

# 2. Activar fallo de pago
curl -X POST "http://localhost:8082/api/checkout/simulate-failure?enabled=true"

# 3. Sin Saga — stock se pierde
curl -X POST "http://localhost:8082/api/checkout/without-saga?orderId=ORD-002&product=Monitor&quantity=3&amount=599.99"

# 4. Con Saga — stock se recupera
curl -X POST "http://localhost:8082/api/checkout/with-saga?orderId=ORD-003&product=Teclado&quantity=5&amount=149.99"

# 5. Ver estado del stock
curl "http://localhost:8082/api/checkout/status"
```

---

## Endpoints

| Endpoint | Método | Descripción |
|---|---|---|
| `/api/checkout/with-saga` | POST | Checkout con Saga — compensación automática |
| `/api/checkout/without-saga` | POST | Checkout sin Saga — demuestra el problema |
| `/api/checkout/simulate-failure` | POST | Activar/desactivar fallo de pago |
| `/api/checkout/status` | GET | Ver stock disponible y estado del sistema |

---

## Delivery Semantics y Saga

En producción con Kafka, las compensaciones deben ser **idempotentes** porque
la semántica at-least-once puede entregar el mensaje de compensación más de una vez.

```
At Least Once → el mensaje llega, puede duplicarse → consumidor idempotente
At Most Once  → el mensaje puede perderse → no apto para compensaciones
Exactly Once  → ideal pero complejo → Kafka Transactions
```

Para compensaciones críticas como liberar stock o reembolsar pagos,
at-least-once + idempotencia es la combinación más confiable en producción.

---

## Entorno

- Spring Boot 3.4.4
- Java 21.0.9 (Eclipse Adoptium)
- Maven 3.9.11
- Windows 11 — AMD64

## Stack

![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.4-6DB33F?style=flat&logo=spring-boot&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat&logo=openjdk&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?style=flat&logo=apache-maven&logoColor=white)

## Serie completa

- [java21-benchmarks](https://github.com/ingmarma/java21-benchmarks) — Virtual Threads, GC, Concurrencia
- [springboot-startup-benchmark](https://github.com/ingmarma/springboot-startup-benchmark) — Startup 44% más rápido
- [springboot-endpoint-benchmark](https://github.com/ingmarma/springboot-endpoint-benchmark) — @Cacheable 97% más rápido
- [springboot-idempotency-demo](https://github.com/ingmarma/springboot-idempotency-demo) — Idempotencia y ConcurrentHashMap
- [springboot-webflux-benchmark](https://github.com/ingmarma/springboot-webflux-benchmark) — WebFlux 116x más rápido
- [springboot-redis-cache](https://github.com/ingmarma/springboot-redis-cache) — Redis vs Caffeine 390x más rápido
- [java-concurrency-lab](https://github.com/ingmarma/java-concurrency-lab) — k6 load test con Virtual Threads
- [springboot-n1-query-demo](https://github.com/ingmarma/springboot-n1-query-demo) — N+1 queries 8.6x más lento

## Autor

**Matías Martínez** — SRE & Backend Engineer
[linkedin.com/in/ingmarma](https://linkedin.com/in/ingmarma) · [github.com/ingmarma](https://github.com/ingmarma)