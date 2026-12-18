package com.sevennstack.autostay.billing.infrastructure;

import com.sevennstack.autostay.TestcontainersConfiguration;
import com.sevennstack.autostay.billing.domain.dto.MonthlyVisitDiscountConfiguration;
import com.sevennstack.autostay.billing.domain.exception.InvalidSystemConfigurationException;
import com.sevennstack.autostay.billing.domain.repository.BillingRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies billing configuration and monthly stay counts against PostgreSQL. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DbBillingRepositoryIntegrationTests {
    private static final ZoneId BUSINESS_TIME_ZONE = ZoneId.of("America/Guatemala");

    @Autowired JdbcTemplate jdbc;
    @Autowired BillingRepository billingRepository;

    private int customerId;
    private int otherCustomerId;
    private int roomTypeId;
    private int roomId;
    private int rateId;
    private int overtimeRateId;
    private int stayShiftId;

    /** Restores the seeded settings and creates isolated rows for stay-count tests. */
    @BeforeEach
    void setUp() {
        restoreDiscountSettings();
        createStayReferences();
    }

    /** Removes test rows and restores the global discount settings. */
    @AfterEach
    void tearDown() {
        if (customerId > 0) {
            jdbc.update("DELETE FROM stay WHERE customer_id = ?", customerId);
            jdbc.update("DELETE FROM customer WHERE id = ?", customerId);
        }
        if (otherCustomerId > 0) {
            jdbc.update("DELETE FROM stay WHERE customer_id = ?", otherCustomerId);
            jdbc.update("DELETE FROM customer WHERE id = ?", otherCustomerId);
        }
        if (roomId > 0) {
            jdbc.update("DELETE FROM room WHERE id = ?", roomId);
        }
        if (rateId > 0) {
            jdbc.update("DELETE FROM rate WHERE id = ?", rateId);
        }
        if (overtimeRateId > 0) {
            jdbc.update("DELETE FROM overtime_rate WHERE id = ?", overtimeRateId);
        }
        if (stayShiftId > 0) {
            jdbc.update("DELETE FROM stay_shift WHERE id = ?", stayShiftId);
        }
        if (roomTypeId > 0) {
            jdbc.update("DELETE FROM room_type WHERE id = ?", roomTypeId);
        }
        restoreDiscountSettings();
    }

    /** Reads the threshold and percentage seeded by migration V13. */
    @Test
    void loadsMonthlyVisitDiscountSettingsFromTheDatabase() {
        MonthlyVisitDiscountConfiguration configuration =
                billingRepository.findMonthlyVisitDiscountConfiguration();

        assertThat(configuration.minimumVisits()).isEqualTo(5);
        assertThat(configuration.discountPercentage()).isEqualByComparingTo("10");
    }

    /** Fails explicitly when one of the required settings is missing. */
    @Test
    void rejectsMissingMonthlyVisitDiscountSettings() {
        jdbc.update("DELETE FROM system_configuration WHERE configuration_key = ?",
                "monthly_visit_discount_percentage");

        assertThatThrownBy(billingRepository::findMonthlyVisitDiscountConfiguration)
                .isInstanceOf(InvalidSystemConfigurationException.class)
                .hasMessageContaining("monthly_visit_discount_percentage");
    }

    /** Fails explicitly when a configured threshold or percentage is invalid. */
    @Test
    void rejectsInvalidMonthlyVisitDiscountSettings() {
        jdbc.update("UPDATE system_configuration SET configuration_value = 'five' "
                + "WHERE configuration_key = 'monthly_visit_discount_min_visits'");
        assertThatThrownBy(billingRepository::findMonthlyVisitDiscountConfiguration)
                .isInstanceOf(InvalidSystemConfigurationException.class)
                .hasMessageContaining("monthly_visit_discount_min_visits");

        jdbc.update("UPDATE system_configuration SET configuration_value = '5' "
                + "WHERE configuration_key = 'monthly_visit_discount_min_visits'");
        jdbc.update("UPDATE system_configuration SET configuration_value = '101' "
                + "WHERE configuration_key = 'monthly_visit_discount_percentage'");
        assertThatThrownBy(billingRepository::findMonthlyVisitDiscountConfiguration)
                .isInstanceOf(InvalidSystemConfigurationException.class)
                .hasMessageContaining("invalid");
    }

    /** Counts only other completed visits inside the Guatemala-local month. */
    @Test
    void countsCompletedStaysInTheHalfOpenLocalMonthExcludingCurrentStay() {
        Instant monthStart = YearMonth.of(2026, 5).atDay(1).atStartOfDay(BUSINESS_TIME_ZONE).toInstant();
        Instant monthEnd = YearMonth.of(2026, 6).atDay(1).atStartOfDay(BUSINESS_TIME_ZONE).toInstant();
        insertCompletedStay(customerId, monthStart);
        insertCompletedStay(customerId, monthStart.plusSeconds(60));
        insertCompletedStay(customerId, monthStart.minusNanos(1_000));
        insertCompletedStay(customerId, monthEnd);
        insertNonCompletedStay(customerId, monthStart.plusSeconds(120), "ACTIVE");
        insertNonCompletedStay(customerId, monthStart.plusSeconds(180), "VOIDED");
        otherCustomerId = createCustomer("O" + suffix());
        insertCompletedStay(otherCustomerId, monthStart.plusSeconds(240));
        int currentStayId = insertCompletedStay(customerId, monthStart.plusSeconds(300));

        // The start boundary is included, while the end boundary and current stay are excluded.
        long count = billingRepository.countCompletedStays(customerId, monthStart, monthEnd, currentStayId);

        assertThat(count).isEqualTo(2);
    }

    /** Creates the customer, room, shift, and rates required by stay foreign keys. */
    private void createStayReferences() {
        String uniqueSuffix = suffix();
        customerId = createCustomer("D" + uniqueSuffix);
        int branchId = jdbc.queryForObject("SELECT id FROM branch WHERE name = 'Sucursal Central'", Integer.class);
        int userId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = 'admin'", Integer.class);
        roomTypeId = jdbc.queryForObject("""
                INSERT INTO room_type (name, description)
                VALUES (?, 'Tipo aislado de prueba')
                RETURNING id
                """, Integer.class, "D" + uniqueSuffix.substring(0, 8));
        stayShiftId = jdbc.queryForObject("""
                INSERT INTO stay_shift (code, name, duration_minutes)
                VALUES (?, 'Prueba descuento', 180)
                RETURNING id
                """, Integer.class, "D" + uniqueSuffix.substring(0, 8));
        roomId = jdbc.queryForObject("""
                INSERT INTO room (branch_id, room_type_id, number, garage_number)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, Integer.class, branchId, roomTypeId, "D" + uniqueSuffix.substring(0, 8),
                "D" + uniqueSuffix.substring(0, 8));
        rateId = jdbc.queryForObject("""
                INSERT INTO rate (room_type_id, stay_shift_id, amount, valid_from)
                VALUES (?, ?, 100, CURRENT_DATE)
                RETURNING id
                """, Integer.class, roomTypeId, stayShiftId);
        overtimeRateId = jdbc.queryForObject("""
                INSERT INTO overtime_rate (room_type_id, hourly_amount, valid_from)
                VALUES (?, 40, CURRENT_DATE)
                RETURNING id
                """, Integer.class, roomTypeId);
        assertThat(userId).isPositive();
    }

    /** Creates a customer with a unique anonymous identifier. */
    private int createCustomer(String anonymousCode) {
        return jdbc.queryForObject("""
                INSERT INTO customer (anonymous_code)
                VALUES (?)
                RETURNING id
                """, Integer.class, anonymousCode);
    }

    /** Creates a completed stay at the supplied check-in instant. */
    private int insertCompletedStay(int stayCustomerId, Instant checkInAt) {
        int userId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = 'admin'", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at,
                                  scheduled_end_at, rate_id, overtime_rate_id, check_out_user_id,
                                  check_out_at, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED')
                RETURNING id
                """, Integer.class, roomId, stayCustomerId, stayShiftId, userId,
                Timestamp.from(checkInAt), Timestamp.from(checkInAt.plusSeconds(10_800)), rateId, overtimeRateId,
                userId, Timestamp.from(checkInAt.plusSeconds(10_800)));
    }

    /** Creates an active or voided stay at the supplied check-in instant. */
    private int insertNonCompletedStay(int stayCustomerId, Instant checkInAt, String status) {
        int userId = jdbc.queryForObject("SELECT id FROM user_account WHERE username = 'admin'", Integer.class);
        return jdbc.queryForObject("""
                INSERT INTO stay (room_id, customer_id, stay_shift_id, check_in_user_id, check_in_at,
                                  scheduled_end_at, rate_id, overtime_rate_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """, Integer.class, roomId, stayCustomerId, stayShiftId, userId,
                Timestamp.from(checkInAt), Timestamp.from(checkInAt.plusSeconds(10_800)), rateId, overtimeRateId,
                status);
    }

    /** Returns a short unique suffix for isolated test rows. */
    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    /** Recreates the default settings if a scenario removed either row. */
    private void restoreDiscountSettings() {
        jdbc.update("""
                INSERT INTO system_configuration (configuration_key, configuration_value)
                VALUES (?, ?), (?, ?)
                ON CONFLICT (configuration_key) DO UPDATE
                SET configuration_value = EXCLUDED.configuration_value
                """, "monthly_visit_discount_min_visits", "5",
                "monthly_visit_discount_percentage", "10");
    }
}