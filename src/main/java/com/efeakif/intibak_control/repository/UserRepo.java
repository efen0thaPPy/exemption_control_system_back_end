package com.efeakif.intibak_control.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.efeakif.intibak_control.entity.User;

public interface UserRepo extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);
}
