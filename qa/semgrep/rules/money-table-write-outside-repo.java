package qa.application;

class PaymentUseCase {
    void bad(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        // ruleid: autostay.money-table-write-outside-repo
        jdbc.update("UPDATE payment SET voided = TRUE WHERE id = ?", 1);
        // ruleid: autostay.money-table-write-outside-repo
        jdbc.update("delete from charge where id = ?", 1);
        // ruleid: autostay.money-table-write-outside-repo
        jdbc.update("INSERT INTO payment_refund (payment_id) VALUES (?)", 1);
        // ok: autostay.money-table-write-outside-repo
        jdbc.query("SELECT * FROM payment WHERE id = ?", (rs, i) -> 1, 1);
        // ok: autostay.money-table-write-outside-repo
        jdbc.update("UPDATE product SET name = ? WHERE id = ?", "x", 1);
    }
}
