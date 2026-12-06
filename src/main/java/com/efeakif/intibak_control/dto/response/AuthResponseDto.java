package com.efeakif.intibak_control.dto.response;

import com.efeakif.intibak_control.enums.Role;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDto {

    private String token;

    @Builder.Default
    private String tokenType = "Bearer";

    private long expiresInMs;

    private String username;

    private String fullName;

    private Role role;
}
