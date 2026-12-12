package com.sevennstack.autostay.identity.domain.repository;

import com.sevennstack.autostay.identity.domain.entity.User;
import java.util.Optional;

public interface UserRepository {
    Optional<User> findByUsernameForUpdate(String username);
    Optional<User> findById(int id);
    void saveLoginState(User user);
}
