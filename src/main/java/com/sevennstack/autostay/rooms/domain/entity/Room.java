package com.sevennstack.autostay.rooms.domain.entity;

import com.sevennstack.autostay.rooms.domain.enums.RoomStatus;
import com.sevennstack.autostay.shared.domain.exception.ConflictException;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Represents a room and validates its operational state transitions. */
@Getter
@AllArgsConstructor
public class Room {
    private final int id;
    private final int branchId;
    private int roomTypeId;
    private String number;
    private String garageNumber;
    private RoomStatus status;
    private Instant statusSince;
    private boolean active;
    private String maintenanceNote;

    public void edit(int roomTypeId, String number, String garageNumber) {
        if (status == RoomStatus.OCCUPIED || status == RoomStatus.RESERVED) {
            throw new ConflictException("room_in_use");
        }
        this.roomTypeId = roomTypeId;
        this.number = number;
        this.garageNumber = garageNumber;
    }

    public void setActive(boolean active) {
        if (this.active == active) return;
        if (status == RoomStatus.OCCUPIED || status == RoomStatus.RESERVED || status == RoomStatus.CLEANING) {
            throw new ConflictException("room_in_use");
        }
        this.active = active;
    }

    public void startMaintenance(String note, Instant now) {
        requireAvailable();
        maintenanceNote = note;
        transitionTo(RoomStatus.MAINTENANCE, now);
    }

    public void endMaintenance(Instant now) {
        if (!active || status != RoomStatus.MAINTENANCE) {
            throw new ConflictException("room_not_in_maintenance");
        }
        maintenanceNote = null;
        transitionTo(RoomStatus.AVAILABLE, now);
    }

    public void assignDirectly(Instant now) {
        requireAvailable();
        transitionTo(RoomStatus.OCCUPIED, now);
    }

    /** Marks an occupied room as needing cleaning after checkout.
     *
     * @param now server timestamp for the status transition
     */
    public void markCleaning(Instant now) {
        if (!active || status != RoomStatus.OCCUPIED) {
            throw new ConflictException("room_not_occupied");
        }
        transitionTo(RoomStatus.CLEANING, now);
    }

    /** Reserves an available room for a pending reservation.
     *
     * @param now server timestamp for the status transition
     */
    public void reserve(Instant now) {
        requireAvailable();
        transitionTo(RoomStatus.RESERVED, now);
    }

    /** Releases a reservation and makes the room available again.
     *
     * @param now server timestamp for the status transition
     */
    public void releaseReservation(Instant now) {
        if (!active || status != RoomStatus.RESERVED) {
            throw new ConflictException("room_not_reserved");
        }
        transitionTo(RoomStatus.AVAILABLE, now);
    }

    /** Occupies a reserved room when its guest arrives.
     *
     * @param now server timestamp for the status transition
     */
    public void occupyReserved(Instant now) {
        if (!active || status != RoomStatus.RESERVED) {
            throw new ConflictException("room_not_reserved");
        }
        transitionTo(RoomStatus.OCCUPIED, now);
    }

    private void requireAvailable() {
        if (!active || status != RoomStatus.AVAILABLE) {
            throw new ConflictException("room_not_available");
        }
    }

    private void transitionTo(RoomStatus status, Instant now) {
        this.status = status;
        this.statusSince = now;
    }
}
