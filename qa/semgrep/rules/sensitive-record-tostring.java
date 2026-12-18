package qa;

// ruleid: autostay.record-sensitive-without-tostring
record ChangePasswordRequest(String currentPassword, String newPassword) { }

// ruleid: autostay.record-sensitive-without-tostring
record CheckInRequest(Integer roomId, String licensePlate, String anonymousCode) { }

// ok: autostay.record-sensitive-without-tostring
record LoginRequest(String username, String password) {
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + ", password=***]";
    }
}

// ok: autostay.record-sensitive-without-tostring
record PaymentRequest(java.math.BigDecimal amount, String paymentMethodCode) { }
