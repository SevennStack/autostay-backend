package qa.infrastructure.http.dto;

// ruleid: autostay.plate-in-response-dto
record ChargeSummaryResponse(int id, String licensePlate) { }

// ruleid: autostay.plate-in-response-dto
record KitchenOrderResponse(int id, String plate) { }

// ok: autostay.plate-in-response-dto
record BoardStayResponse(int id, String plate) { }

// ok: autostay.plate-in-response-dto
record ReservationResponse(int id, String plate) { }

// ok: autostay.plate-in-response-dto
record PaymentResponse(int id, java.math.BigDecimal amount) { }
