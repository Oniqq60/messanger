package com.messenger.service;

import com.messenger.dto.*;
import com.messenger.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Testcontainers
@EmbeddedKafka(partitions = 1, topics = {"user.events"})
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class UserServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine")
    ).withDatabaseName("user_test_db")
            .withUsername("test")
            .withPassword("test");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine")
    ).withExposedPorts(6379);

    @DynamicPropertySource
    static void overrideProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379).toString());
    }

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserProfileService profileService;

    private String refreshToken;
    private String userId;

    @Test
    @Order(1)
    void register_success() {
        RegisterRequestDto req = RegisterRequestDto.builder()
                .phone("+79991234567")
                .username("testuser")
                .password("SecurePass123!")
                .build();

        AuthResponseDto response = authService.register(req);

        assertThat(response.getUserId()).isNotBlank();
        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotBlank();

        this.refreshToken = response.getRefreshToken();
        this.userId = response.getUserId();
    }

    @Test
    @Order(2)
    void login_success() {
        AuthRequestDto req = AuthRequestDto.builder()
                .phone("+79991234567")
                .password("SecurePass123!")
                .build();

        AuthResponseDto response = authService.login(req);

        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getAccessToken()).isNotBlank();
    }

    @Test
    @Order(3)
    void refreshToken_success() {
        RefreshTokenRequestDto req = new RefreshTokenRequestDto(refreshToken);
        AuthResponseDto response = authService.refreshToken(req);

        assertThat(response.getRefreshToken()).isNotEqualTo(refreshToken); // Новый токен
    }

    @Test
    @Order(4)
    void getProfile_success() {
        UserProfileResponseDto profile = profileService.getProfile(java.util.UUID.fromString(userId));

        assertThat(profile.getUsername()).isEqualTo("testuser");
        assertThat(profile.getPresence()).isNotNull();
    }

    @Test
    @Order(5)
    void logout_success() {
        authService.logout(refreshToken, "127.0.0.1");

        // Токен должен стать невалидным
        assertThatThrownBy(() -> authService.refreshToken(new RefreshTokenRequestDto(refreshToken)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}