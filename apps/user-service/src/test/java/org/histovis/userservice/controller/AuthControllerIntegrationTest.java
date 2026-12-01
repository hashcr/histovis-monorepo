package org.histovis.userservice.controller;

import org.histovis.userservice.dto.*;
import org.histovis.userservice.model.User;
import org.histovis.userservice.repository.UserRepository;
import org.histovis.userservice.utils.Constants;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class AuthControllerIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    public static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18")
            .withDatabaseName("testdb")
            .withUsername("test")
            .withPassword("testpass");

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();

        User user = new User();
        user.setUsername("testuser@ucr.ac.cr");
        user.setFirstName("Test");
        user.setLastName("User");
        user.setPassword(passwordEncoder.encode("123queso"));
        user.setAdmin(false);
        user.setActive(true);
        userRepository.save(user);

        User admin = new User();
        admin.setUsername("admin@ucr.ac.cr");
        admin.setFirstName("Admin");
        admin.setLastName("Boss");
        admin.setPassword(passwordEncoder.encode("adminSecret123"));
        admin.setAdmin(true);
        admin.setActive(true);
        userRepository.save(admin);
    }

    private LoginResponse performLogin(String username, String password, HttpStatus expectedStatus) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<LoginResponse> response = restTemplate.postForEntity(
                Constants.AUTH_BASE_URL + Constants.LOGIN_URL,
                new HttpEntity<>(request, headers),
                LoginResponse.class
        );
        assertThat(response.getStatusCode()).isEqualTo(expectedStatus);
        return response.getBody();
    }

    private HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void login_shouldReturnJwtToken_whenCredentialsAreOk() {
        LoginResponse body = performLogin("testuser@ucr.ac.cr", "123queso", HttpStatus.OK);
        Assertions.assertNotNull(body);
        assertThat(body.getUser()).isNotNull();
        assertThat(body.getUser().getToken()).isNotBlank();
        assertThat(body.getUser().isMustChangePassword()).isFalse();
    }

    @Test
    void login_shouldReturn401_whenCredentialsAreInvalid() {
        performLogin("testuser@ucr.ac.cr", "badpasswd", HttpStatus.UNAUTHORIZED);
    }

    @Test
    void adminCreateResetInactiveAndChangePasswordFlow_shouldWorkEndToEnd() {
        String adminToken = performLogin("admin@ucr.ac.cr", "adminSecret123", HttpStatus.OK)
                .getUser().getToken();

        // 1. Non-admin should receive 403 on /api/auth/users
        String regularToken = performLogin("testuser@ucr.ac.cr", "123queso", HttpStatus.OK)
                .getUser().getToken();
        ResponseEntity<String> forbiddenRes = restTemplate.exchange(
                Constants.USERS_BASE_URL,
                HttpMethod.GET,
                new HttpEntity<>(bearerHeaders(regularToken)),
                String.class
        );
        assertThat(forbiddenRes.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 2. Admin creates a new user -> gets default password <localPart>54321 and mustChangePassword=true
        CreateUserRequest createReq = new CreateUserRequest("ana.solano@ucr.ac.cr", "Ana", "Solano", false, true);
        ResponseEntity<AdminUserDto> createRes = restTemplate.postForEntity(
                Constants.USERS_BASE_URL,
                new HttpEntity<>(createReq, bearerHeaders(adminToken)),
                AdminUserDto.class
        );
        assertThat(createRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        AdminUserDto created = Objects.requireNonNull(createRes.getBody());
        assertThat(created.isMustChangePassword()).isTrue();

        // 3. New user logs in with default password -> mustChangePassword=true
        LoginResponse firstLogin = performLogin("ana.solano@ucr.ac.cr", "ana.solano54321", HttpStatus.OK);
        assertThat(firstLogin.getUser().isMustChangePassword()).isTrue();

        // 4. User changes password -> mustChangePassword becomes false
        ChangePasswordRequest changeReq = new ChangePasswordRequest("ana.solano54321", "NewSecurePass99!");
        ResponseEntity<LoginResponse> changeRes = restTemplate.postForEntity(
                Constants.AUTH_BASE_URL + Constants.CHANGE_PASSWORD_URL,
                new HttpEntity<>(changeReq, bearerHeaders(firstLogin.getUser().getToken())),
                LoginResponse.class
        );
        assertThat(changeRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(Objects.requireNonNull(changeRes.getBody()).getUser().isMustChangePassword()).isFalse();

        // 5. Admin deactivates user -> login fails with 403 Forbidden
        UpdateUserRequest deactivateReq = new UpdateUserRequest("ana.solano@ucr.ac.cr", "Ana", "Solano", false, false);
        ResponseEntity<AdminUserDto> updateRes = restTemplate.exchange(
                Constants.USERS_BASE_URL + "/" + created.getId(),
                HttpMethod.PUT,
                new HttpEntity<>(deactivateReq, bearerHeaders(adminToken)),
                AdminUserDto.class
        );
        assertThat(updateRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(Objects.requireNonNull(updateRes.getBody()).isActive()).isFalse();
        performLogin("ana.solano@ucr.ac.cr", "NewSecurePass99!", HttpStatus.FORBIDDEN);

        // 6. Admin reactivates and resets password -> default password works again with mustChangePassword=true
        UpdateUserRequest activateReq = new UpdateUserRequest("ana.solano@ucr.ac.cr", "Ana", "Solano", false, true);
        restTemplate.exchange(
                Constants.USERS_BASE_URL + "/" + created.getId(),
                HttpMethod.PUT,
                new HttpEntity<>(activateReq, bearerHeaders(adminToken)),
                AdminUserDto.class
        );
        ResponseEntity<AdminUserDto> resetRes = restTemplate.postForEntity(
                Constants.USERS_BASE_URL + "/" + created.getId() + "/reset-password",
                new HttpEntity<>(bearerHeaders(adminToken)),
                AdminUserDto.class
        );
        assertThat(resetRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        LoginResponse afterReset = performLogin("ana.solano@ucr.ac.cr", "ana.solano54321", HttpStatus.OK);
        assertThat(afterReset.getUser().isMustChangePassword()).isTrue();
    }

    @Test
    void adminBatchCsvUpload_shouldCreateUsersWithDefaultPasswords() {
        String adminToken = performLogin("admin@ucr.ac.cr", "adminSecret123", HttpStatus.OK)
                .getUser().getToken();

        String csv = "email,firstName,lastName,isAdmin\n" +
                "luis.mora@ucr.ac.cr,Luis,Mora,false\n" +
                "testuser@ucr.ac.cr,Duplicate,User,false\n";

        ByteArrayResource resource = new ByteArrayResource(csv.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "users.csv";
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", resource);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        ResponseEntity<BatchUploadResponse> batchRes = restTemplate.postForEntity(
                Constants.USERS_BASE_URL + "/batch",
                new HttpEntity<>(body, headers),
                BatchUploadResponse.class
        );

        assertThat(batchRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        BatchUploadResponse batchBody = Objects.requireNonNull(batchRes.getBody());
        assertThat(batchBody.getCreatedCount()).isEqualTo(1);
        assertThat(batchBody.getSkippedCount()).isEqualTo(1);

        LoginResponse importedLogin = performLogin("luis.mora@ucr.ac.cr", "luis.mora54321", HttpStatus.OK);
        assertThat(importedLogin.getUser().isMustChangePassword()).isTrue();
    }

    @DynamicPropertySource
    static void datasourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }
}
