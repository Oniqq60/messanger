package com.messenger.service;

import com.messenger.dto.AuthRequestDto;
import com.messenger.dto.AuthResponseDto;
import com.messenger.dto.RegisterRequestDto;
import com.messenger.entity.User;
import com.messenger.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

@SpringBootTest
@Testcontainers
@EmbeddedKafka(partitions = 1, topics = {"user.events"})
@ActiveProfiles("test")
class AuthServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine")
    )
            .withDatabaseName("user_test_db")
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
        // ✅ Kafka автоматически конфигурируется через @EmbeddedKafka
    }

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @MockBean
    private UserEventPublisher eventPublisher;

    @MockBean
    private KeycloakService keycloakService;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void register_success() {
        RegisterRequestDto request = RegisterRequestDto.builder()
                .phone("+79991234567")
                .email("test@example.com")
                .username("testuser")
                .password("SecurePass123!")
                .build();

        AuthResponseDto response = authService.register(request);

        assertThat(response).isNotNull();
        assertThat(response.getUserId()).isNotBlank();
        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotBlank();

        User savedUser = userRepository.findById(java.util.UUID.fromString(response.getUserId())).orElseThrow();
        assertThat(savedUser.getPhone()).isEqualTo(request.getPhone());
        assertThat(savedUser.getUsername()).isEqualTo(request.getUsername());
        assertThat(savedUser.getPasswordHash()).isNotEqualTo(request.getPassword());

        verify(eventPublisher).publishUserRegistered(any(User.class));
        verify(keycloakService).createUserInKeycloak(any(), any(), any(), any());
    }

    @Test
    void login_success() {
        RegisterRequestDto registerReq = RegisterRequestDto.builder()
                .phone("+79991234567")
                .username("testuser")
                .password("SecurePass123!")
                .build();
        authService.register(registerReq);

        AuthRequestDto loginReq = AuthRequestDto.builder()
                .phone("+79991234567")
                .password("SecurePass123!")
                .build();

        AuthResponseDto response = authService.login(loginReq);

        assertThat(response.getUserId()).isNotBlank();
        assertThat(response.getAccessToken()).isNotBlank();
    }

    @Test
    void login_invalid_password() {
        RegisterRequestDto registerReq = RegisterRequestDto.builder()
                .phone("+79991234567")
                .username("testuser")
                .password("SecurePass123!")
                .build();
        authService.register(registerReq);

        AuthRequestDto loginReq = AuthRequestDto.builder()
                .phone("+79991234567")
                .password("WrongPassword!")
                .build();

        assertThatThrownBy(() -> authService.login(loginReq))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid phone or password");
    }

    @Test
    void register_duplicate_phone() {
        RegisterRequestDto request1 = RegisterRequestDto.builder()
                .phone("+79991234567")
                .username("testuser1")
                .password("SecurePass123!")
                .build();
        authService.register(request1);

        RegisterRequestDto request2 = RegisterRequestDto.builder()
                .phone("+79991234567")
                .username("testuser2")
                .password("SecurePass123!")
                .build();

        assertThatThrownBy(() -> authService.register(request2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
    }
}