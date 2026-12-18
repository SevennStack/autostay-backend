package com.sevennstack.autostay.identity.domain.repository;

import com.sevennstack.autostay.identity.domain.entity.User;
import com.sevennstack.autostay.identity.domain.dto.UserQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.Optional;

public interface UserRepository {
    Optional<User> findByUsernameForUpdate(String username);
    Optional<User> findById(int id);
    Optional<User> findByIdForUpdate(int id);
    PageResult<User> search(UserQuery query);
    int create(User user);
    void saveProfile(User user);
    void saveLoginState(User user);

    boolean staffShiftExists(int staffShiftId);
}
