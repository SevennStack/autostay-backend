package com.sevennstack.autostay.stays.infrastructure.db;

import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import com.sevennstack.autostay.stays.domain.dto.CustomerIdentity;
import com.sevennstack.autostay.stays.domain.repository.CustomerRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Implements customer identity persistence with JDBC. */
@Repository
public class DbCustomerRepository implements CustomerRepository {
    private final JdbcTemplate jdbcTemplate;

    /** Creates the customer repository.
     *
     * @param jdbcTemplate database access helper
     */
    public DbCustomerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Finds customer rows matching the supplied unique identifiers.
     *
     * @param licensePlate normalized plate, or null
     * @param anonymousCode trimmed anonymous code, or null
     * @return matching customer rows
     */
    @Override
    public List<CustomerIdentity> findMatching(String licensePlate, String anonymousCode) {
        String sql;
        Object[] parameters;
        if (licensePlate != null && anonymousCode != null) {
            sql = "SELECT id, license_plate, anonymous_code FROM customer WHERE license_plate = ? OR anonymous_code = ?";
            parameters = new Object[] {licensePlate, anonymousCode};
        } else if (licensePlate != null) {
            sql = "SELECT id, license_plate, anonymous_code FROM customer WHERE license_plate = ?";
            parameters = new Object[] {licensePlate};
        } else {
            sql = "SELECT id, license_plate, anonymous_code FROM customer WHERE anonymous_code = ?";
            parameters = new Object[] {anonymousCode};
        }

        // Convert the database rows into customer identity records.
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, parameters);
        List<CustomerIdentity> matches = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            matches.add(mapCustomer(row));
        }
        return matches;
    }

    /** Inserts a new customer and maps duplicate identifiers to a domain conflict.
     *
     * @param licensePlate normalized plate, or null
     * @param anonymousCode trimmed anonymous code, or null
     * @return inserted customer identifier
     */
    @Override
    public int create(String licensePlate, String anonymousCode) {
        try {
            return jdbcTemplate.queryForObject("""
                    INSERT INTO customer (license_plate, anonymous_code)
                    VALUES (?, ?) RETURNING id
                    """, Integer.class, licensePlate, anonymousCode);
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("customer_identifier_conflict");
        }
    }

    /** Adds identifiers only when the stored values are absent or identical.
     *
     * @param customerId customer to update
     * @param licensePlate desired plate, or null
     * @param anonymousCode desired code, or null
     * @return true when one row was updated
     */
    @Override
    public boolean attachMissingIdentifiers(int customerId, String licensePlate, String anonymousCode) {
        try {
            int updatedRows = jdbcTemplate.update("""
                    UPDATE customer
                    SET license_plate = COALESCE(license_plate, ?), anonymous_code = COALESCE(anonymous_code, ?)
                    WHERE id = ? AND (license_plate IS NULL OR license_plate = ?)
                        AND (anonymous_code IS NULL OR anonymous_code = ?)
                    """, licensePlate, anonymousCode, customerId, licensePlate, anonymousCode);
            return updatedRows == 1;
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("customer_identifier_conflict");
        }
    }

    /** Converts a JDBC row into a customer identity. */
    private CustomerIdentity mapCustomer(Map<String, Object> row) {
        int id = ((Number) row.get("id")).intValue();
        Object plateValue = row.get("license_plate");
        Object codeValue = row.get("anonymous_code");
        String licensePlate = plateValue == null ? null : plateValue.toString();
        String anonymousCode = codeValue == null ? null : codeValue.toString();
        return new CustomerIdentity(id, licensePlate, anonymousCode);
    }
}