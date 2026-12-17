package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.BoardRoomDetails;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

public interface RoomBoardRepository {
    Map<Integer, BoardRoomDetails> findDetails(Set<Integer> roomIds);
    String revision(int branchId, Instant now, int shiftAlertMinutes);
}
