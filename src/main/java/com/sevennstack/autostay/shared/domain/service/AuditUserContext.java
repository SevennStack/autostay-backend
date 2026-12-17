package com.sevennstack.autostay.shared.domain.service;

/** Defines how an authenticated actor is associated with database audit triggers. */
public interface AuditUserContext {
    /** Sets the current transaction's audit user.
     *
     * @param userId authenticated user identifier
     */
    void setCurrentUser(int userId);

    /** Clears the transaction-local audit user for automated system events. */
    void clearCurrentUser();
}