package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RoomTypeRepository {
    // Small reference catalog intentionally returned in full for type selectors.
    List<RoomType> findCatalog();
    Optional<RoomType> findById(int id);
    List<RoomType> findByIds(Set<Integer> ids);
}
