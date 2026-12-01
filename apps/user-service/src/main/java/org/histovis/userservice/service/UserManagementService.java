package org.histovis.userservice.service;

import lombok.extern.slf4j.Slf4j;
import org.histovis.commons.jwt.JwtUtil;
import org.histovis.userservice.dto.*;
import org.histovis.userservice.model.User;
import org.histovis.userservice.repository.UserRepository;
import org.histovis.userservice.utils.PasswordUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import static org.histovis.userservice.utils.Constants.ADMIN_ROLE;
import static org.histovis.userservice.utils.Constants.USER_ROLE;

@Slf4j
@Service
@Transactional
public class UserManagementService {

    private static final Pattern SIMPLE_EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public UserManagementService(UserRepository userRepository,
                                 PasswordEncoder passwordEncoder,
                                 JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    public UserDto buildAuthUserDto(User user) {
        List<String> roles = user.isAdmin()
                ? List.of(USER_ROLE, ADMIN_ROLE)
                : List.of(USER_ROLE);
        String token = jwtUtil.generateToken(user.getUsername(), roles);
        return new UserDto(
                user.getUsername(),
                user.getFirstName(),
                user.getLastName(),
                user.isAdmin(),
                user.isMustChangePassword(),
                token
        );
    }

    public AdminUserDto toAdminDto(User user) {
        return new AdminUserDto(
                user.getId(),
                user.getUsername(),
                user.getFirstName(),
                user.getLastName(),
                user.isAdmin(),
                user.isActive(),
                user.isMustChangePassword()
        );
    }

    public LoginResponse changePassword(String username, ChangePasswordRequest request) {
        User user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new NoSuchElementException("User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String defaultPwd = PasswordUtils.defaultPasswordForEmail(user.getUsername());
        if (request.getNewPassword().equals(defaultPwd)) {
            throw new IllegalArgumentException("New password cannot be the default password");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from your current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
        User saved = userRepository.save(user);
        log.info("Password updated for user: {}", saved.getUsername());

        return new LoginResponse(buildAuthUserDto(saved));
    }

    @Transactional(readOnly = true)
    public UserPageResponse listUsers(Boolean active, String search, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String safeSearch = search == null ? "" : search.trim();

        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.asc("lastName"), Sort.Order.asc("firstName"), Sort.Order.asc("username"))
        );

        Page<User> result = userRepository.searchUsers(active, safeSearch, pageable);
        List<AdminUserDto> dtos = result.getContent().stream().map(this::toAdminDto).toList();

        return new UserPageResponse(
                dtos,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    public AdminUserDto createUser(CreateUserRequest request) {
        String email = request.getUsername().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByUsernameIgnoreCase(email).isPresent()) {
            throw new IllegalArgumentException("A user with email '" + email + "' already exists");
        }

        String defaultPwd = PasswordUtils.defaultPasswordForEmail(email);

        User user = new User();
        user.setUsername(email);
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setAdmin(request.isAdmin());
        user.setActive(request.getIsActive() == null || request.getIsActive());
        user.setPassword(passwordEncoder.encode(defaultPwd));
        user.setMustChangePassword(true);

        User saved = userRepository.save(user);
        log.info("Admin created user: {} (isAdmin={}, isActive={})", saved.getUsername(), saved.isAdmin(), saved.isActive());
        return toAdminDto(saved);
    }

    public AdminUserDto updateUser(Long id, UpdateUserRequest request, String callerUsername) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("User not found with id: " + id));

        String newEmail = request.getUsername().trim().toLowerCase(Locale.ROOT);
        userRepository.findByUsernameIgnoreCase(newEmail).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new IllegalArgumentException("Another user already uses email '" + newEmail + "'");
            }
        });

        boolean isSelf = callerUsername != null && user.getUsername().equalsIgnoreCase(callerUsername);
        if (isSelf) {
            if (!request.isActive()) {
                throw new IllegalArgumentException("You cannot deactivate your own account");
            }
            if (!request.isAdmin()) {
                throw new IllegalArgumentException("You cannot remove admin privileges from your own account");
            }
        }

        user.setUsername(newEmail);
        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setAdmin(request.isAdmin());
        user.setActive(request.isActive());

        User saved = userRepository.save(user);
        log.info("Admin updated user id={} ({}) isAdmin={} isActive={}", saved.getId(), saved.getUsername(), saved.isAdmin(), saved.isActive());
        return toAdminDto(saved);
    }

    public AdminUserDto resetPassword(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("User not found with id: " + id));

        String defaultPwd = PasswordUtils.defaultPasswordForEmail(user.getUsername());
        user.setPassword(passwordEncoder.encode(defaultPwd));
        user.setMustChangePassword(true);

        User saved = userRepository.save(user);
        log.info("Admin reset password to default for user id={} ({})", saved.getId(), saved.getUsername());
        return toAdminDto(saved);
    }

    public BatchUploadResponse importUsersFromCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty");
        }

        int created = 0;
        int skipped = 0;
        int errors = 0;
        List<BatchUploadResponse.RowResult> results = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {

            String line;
            int lineNumber = 0;
            int emailIdx = 0;
            int firstNameIdx = 1;
            int lastNameIdx = 2;
            int adminIdx = 3;
            boolean headerChecked = false;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }
                if (line.isBlank()) {
                    continue;
                }

                char delimiter = detectDelimiter(line);
                List<String> cols = parseCsvLine(line, delimiter);
                if (cols.stream().allMatch(String::isBlank)) {
                    continue;
                }

                if (!headerChecked) {
                    headerChecked = true;
                    if (looksLikeHeader(cols)) {
                        for (int i = 0; i < cols.size(); i++) {
                            String h = cols.get(i).trim().toLowerCase(Locale.ROOT).replaceAll("[_\\s-]+", "");
                            if (h.equals("email") || h.equals("username") || h.equals("correo")) {
                                emailIdx = i;
                            } else if (h.equals("firstname") || h.equals("nombre") || h.equals("first")) {
                                firstNameIdx = i;
                            } else if (h.equals("lastname") || h.equals("apellidos") || h.equals("apellido") || h.equals("last")) {
                                lastNameIdx = i;
                            } else if (h.equals("isadmin") || h.equals("admin")) {
                                adminIdx = i;
                            }
                        }
                        continue;
                    }
                }

                String email = getCol(cols, emailIdx).trim().toLowerCase(Locale.ROOT);
                String firstName = getCol(cols, firstNameIdx).trim();
                String lastName = getCol(cols, lastNameIdx).trim();
                String adminRaw = getCol(cols, adminIdx).trim().toLowerCase(Locale.ROOT);

                if (email.isEmpty() || !SIMPLE_EMAIL_PATTERN.matcher(email).matches()) {
                    errors++;
                    results.add(new BatchUploadResponse.RowResult(lineNumber, email, "ERROR", "Invalid or missing email"));
                    continue;
                }
                if (firstName.isEmpty() || lastName.isEmpty()) {
                    errors++;
                    results.add(new BatchUploadResponse.RowResult(lineNumber, email, "ERROR", "First name and last name are required"));
                    continue;
                }
                if (userRepository.findByUsernameIgnoreCase(email).isPresent()) {
                    skipped++;
                    results.add(new BatchUploadResponse.RowResult(lineNumber, email, "SKIPPED", "User already exists"));
                    continue;
                }

                boolean isAdmin = adminRaw.equals("true") || adminRaw.equals("1") || adminRaw.equals("yes") || adminRaw.equals("si");
                String defaultPwd = PasswordUtils.defaultPasswordForEmail(email);

                User u = new User();
                u.setUsername(email);
                u.setFirstName(firstName);
                u.setLastName(lastName);
                u.setAdmin(isAdmin);
                u.setActive(true);
                u.setPassword(passwordEncoder.encode(defaultPwd));
                u.setMustChangePassword(true);
                userRepository.save(u);

                created++;
                results.add(new BatchUploadResponse.RowResult(lineNumber, email, "CREATED", "Created with default password"));
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to parse CSV upload: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Could not read CSV file: " + e.getMessage());
        }

        log.info("Batch CSV user import completed: created={}, skipped={}, errors={}", created, skipped, errors);
        return new BatchUploadResponse(created, skipped, errors, results);
    }

    private static String getCol(List<String> cols, int index) {
        return (index >= 0 && index < cols.size()) ? cols.get(index) : "";
    }

    private static char detectDelimiter(String line) {
        long commas = line.chars().filter(c -> c == ',').count();
        long semis = line.chars().filter(c -> c == ';').count();
        return semis > commas ? ';' : ',';
    }

    private static boolean looksLikeHeader(List<String> cols) {
        for (String col : cols) {
            String normalized = col.trim().toLowerCase(Locale.ROOT).replaceAll("[_\\s-]+", "");
            if (normalized.equals("email") || normalized.equals("username") || normalized.equals("correo")
                    || normalized.equals("firstname") || normalized.equals("nombre")) {
                return true;
            }
        }
        return false;
    }

    private static List<String> parseCsvLine(String line, char delimiter) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == delimiter && !inQuotes) {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
