package com.sevennstack.autostay.rooms.application.usecase;

import com.sevennstack.autostay.rooms.domain.dto.RoomType;
import com.sevennstack.autostay.rooms.domain.repository.RoomTypeRepository;
import com.sevennstack.autostay.shared.domain.dto.AuthenticatedUser;
import com.sevennstack.autostay.shared.domain.enums.Role;
import com.sevennstack.autostay.shared.domain.exception.ForbiddenException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomTypesUseCase {
    private final RoomTypeRepository roomTypeRepository;

    public RoomTypesUseCase(RoomTypeRepository roomTypeRepository) {
        this.roomTypeRepository = roomTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<RoomType> catalog(AuthenticatedUser actor) {
        if (actor == null || (actor.role() != Role.ADMINISTRATOR && actor.role() != Role.MANAGER
                && actor.role() != Role.RECEPTIONIST)) throw new ForbiddenException();
        return roomTypeRepository.findCatalog();
    }
}
