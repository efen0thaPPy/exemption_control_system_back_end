package com.efeakif.intibak_control;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.efeakif.intibak_control.controller.AdminUserController;
import com.efeakif.intibak_control.controller.ApplicationController;
import com.efeakif.intibak_control.controller.AuthController;
import com.efeakif.intibak_control.controller.ErciyesCourseController;
import com.efeakif.intibak_control.controller.VectorStoreController;
import com.efeakif.intibak_control.dto.response.ApplicationResponseDto;
import com.efeakif.intibak_control.entity.User;
import com.efeakif.intibak_control.enums.Role;
import com.efeakif.intibak_control.exception.GlobalExceptionHandler;
import com.efeakif.intibak_control.security.JwtAuthenticationFilter;
import com.efeakif.intibak_control.security.JwtService;
import com.efeakif.intibak_control.security.RestAccessDeniedHandler;
import com.efeakif.intibak_control.security.RestAuthenticationEntryPoint;
import com.efeakif.intibak_control.security.SecurityConfig;
import com.efeakif.intibak_control.service.ApplicationService;
import com.efeakif.intibak_control.service.AuthService;
import com.efeakif.intibak_control.service.ErciyesCourseService;
import com.efeakif.intibak_control.service.UserService;
import com.efeakif.intibak_control.service.ai.VectorStoreService;

@WebMvcTest(controllers = {
        ApplicationController.class,
        ErciyesCourseController.class,
        VectorStoreController.class,
        AuthController.class,
        AdminUserController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "jwt.secret=dGhpcy1pcy1hLXZlcnktc2VjdXJlLXRlc3Qta2V5LWZvci1qd3QtMjU2Yml0cw==",
        "jwt.expiration-ms=3600000"
})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private UserDetailsService userDetailsService;

    @MockBean
    private ApplicationService applicationService;

    @MockBean
    private ErciyesCourseService erciyesCourseService;

    @MockBean
    private VectorStoreService vectorStoreService;

    @MockBean
    private AuthService authService;

    @MockBean
    private UserService userService;

    private User committeeUser;
    private User adminUser;
    private User disabledUser;
    private String committeeToken;
    private String adminToken;
    private String disabledToken;

    @BeforeEach
    void setUp() {
        committeeUser = User.builder()
                .id(1L)
                .username("committee1")
                .password("hashed")
                .fullName("Committee Member")
                .role(Role.COMMITTEE)
                .enabled(true)
                .build();

        adminUser = User.builder()
                .id(2L)
                .username("admin1")
                .password("hashed")
                .fullName("Admin User")
                .role(Role.ADMIN)
                .enabled(true)
                .build();

        disabledUser = User.builder()
                .id(3L)
                .username("disabled1")
                .password("hashed")
                .fullName("Disabled User")
                .role(Role.ADMIN)
                .enabled(false)
                .build();

        when(userDetailsService.loadUserByUsername("committee1")).thenReturn(committeeUser);
        when(userDetailsService.loadUserByUsername("admin1")).thenReturn(adminUser);
        when(userDetailsService.loadUserByUsername("disabled1")).thenReturn(disabledUser);

        committeeToken = jwtService.generateToken(committeeUser);
        adminToken = jwtService.generateToken(adminUser);
        disabledToken = jwtService.generateToken(disabledUser);

        when(erciyesCourseService.findAcademicYears()).thenReturn(List.of("2024-2025"));
        when(applicationService.getApplication("APP-1234")).thenReturn(new ApplicationResponseDto());
        when(applicationService.getApplications(any())).thenReturn(List.of());
        when(userService.getAllUsers()).thenReturn(List.of());
    }

    @Test
    void publicEndpoints_shouldBeAccessibleWithoutToken() throws Exception {
        mockMvc.perform(get("/api/erciyes/academic-years"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/applications/APP-1234"))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpoints_withoutToken_shouldReturn401Json() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/applications/APP-1234/pdfs/transcripts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(delete("/api/vector-store/truncate"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwt_shouldReturn401InsteadOf500() throws Exception {
        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer not.a.real.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void committeeRole_canReviewApplications_butCannotAccessAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + committeeToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + committeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("committee1"))
                .andExpect(jsonPath("$.role").value("COMMITTEE"));

        mockMvc.perform(delete("/api/vector-store/truncate")
                        .header("Authorization", "Bearer " + committeeToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + committeeToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void adminRole_canAccessCommitteeAndAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/vector-store/truncate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void disabledUserWithExistingJwt_shouldBeRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/applications")
                        .header("Authorization", "Bearer " + disabledToken))
                .andExpect(status().isUnauthorized());
    }
}
