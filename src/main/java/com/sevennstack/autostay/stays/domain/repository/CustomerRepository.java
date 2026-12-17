package com.sevennstack.autostay.stays.domain.repository;

import com.sevennstack.autostay.stays.domain.dto.CustomerIdentity;
import java.util.List;

/** Defines persistence operations for customer identity resolution. */
public interface CustomerRepository {
    /** Finds customers matching either supplied identifier.
     *
     * @param licensePlate normalized plate, or null
     * @param anonymousCode trimmed anonymous code, or null
     * @return matching customers, including both when the identifiers belong to different records
     */
    List<CustomerIdentity> findMatching(String licensePlate, String anonymousCode);

    /** Creates a customer with at least one unique identifier.
     *
     * @param licensePlate normalized plate, or null
     * @param anonymousCode trimmed anonymous code, or null
     * @return new customer identifier
     */
    int create(String licensePlate, String anonymousCode);

    /** Adds identifiers that are missing from an existing customer without replacing stored values.
     *
     * @param customerId customer to update
     * @param licensePlate desired plate, or null
     * @param anonymousCode desired anonymous code, or null
     * @return true when the customer row was updated
     */
    boolean attachMissingIdentifiers(int customerId, String licensePlate, String anonymousCode);
}