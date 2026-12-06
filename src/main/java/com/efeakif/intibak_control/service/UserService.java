package com.efeakif.intibak_control.service;

import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.efeakif.intibak_control.dto.request.CreateUserRequestDto;
import com.efeakif.intibak_control.dto.response.UserResponseDto;
import com.efeakif.intibak_control.entity.User;
import com.efeakif.intibak_control.exception.ConflictedState;
import com.efeakif.intibak_control.exception.ResourceNotFoundException;
import com.efeakif.intibak_control.repository.UserRepo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepo userRepo;
    private final PasswordEncoder passwordEncoder;

    public UserResponseDto createUser(CreateUserRequestDto request) {
        if (userRepo.existsByUsername(request.getUsername())) {
            throw new ConflictedState("Username already exists: " + request.getUsername());
        }

        User user = User.builder()
                .username(request.getUsername())
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .role(request.getRole())
                .enabled(true)
                .build();

        return UserResponseDto.from(userRepo.save(user));
    }

    public List<UserResponseDto> getAllUsers() {
        return userRepo.findAll().stream()
                .map(UserResponseDto::from)
                .toList();
    } 

    public UserResponseDto setUserEnabled(Long userId, boolean enabled, User currentAdmin) {
        User target = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (!enabled && target.getId() == currentAdmin.getId()) {
            throw new ConflictedState("You cannot disable your own account");
        }

        target.setEnabled(enabled);
        return UserResponseDto.from(userRepo.save(target));
    }
}
