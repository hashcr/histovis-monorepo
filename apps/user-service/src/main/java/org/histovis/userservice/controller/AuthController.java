package org.histovis.userservice.controller;

import jakarta.validation.Valid;
import org.histovis.userservice.dto.ChangePasswordRequest;
import org.histovis.userservice.dto.LoginRequest;
import org.histovis.userservice.dto.LoginResponse;
import org.histovis.userservice.model.User;
import org.histovis.userservice.repository.UserRepository;
import org.histovis.userservice.service.UserManagementService;
import org.histovis.userservice.utils.Constants;
import org.histovis.userservice.utils.PasswordUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(Constants.AUTH_BASE_URL)
public class AuthController {

    private final AuthenticationManager authManager;
    private final UserRepository userRepository;
    private final UserManagementService userManagementService;

    public AuthController(AuthenticationManager authManager,
                          UserRepository userRepository,
                          UserManagementService userManagementService) {
        this.authManager = authManager;
        this.userRepository = userRepository;
        this.userManagementService = userManagementService;
    }

    @PostMapping(Constants.LOGIN_URL)
    public LoginResponse login(@RequestBody @Valid LoginRequest request) {
        String rawUsername = request.getUsername() == null ? "" : request.getUsername().trim();
        try {
            authManager.authenticate(
                    new UsernamePasswordAuthenticationToken(rawUsername, request.getPassword()));

            User user = userRepository.findByUsernameIgnoreCase(rawUsername)
                    .orElseThrow(() -> new BadCredentialsException("Invalid login credentials"));

            if (!user.isActive()) {
                throw new DisabledException("Account is inactive");
            }

            boolean usedDefaultPassword = request.getPassword().equals(
                    PasswordUtils.defaultPasswordForEmail(user.getUsername()));
            if (usedDefaultPassword && !user.isMustChangePassword()) {
                user.setMustChangePassword(true);
                user = userRepository.save(user);
            }

            return new LoginResponse(userManagementService.buildAuthUserDto(user));
        } catch (DisabledException e) {
            throw e;
        } catch (AuthenticationException e) {
            throw new BadCredentialsException("Invalid login credentials");
        }
    }

    @PostMapping(Constants.CHANGE_PASSWORD_URL)
    public LoginResponse changePassword(@RequestBody @Valid ChangePasswordRequest request,
                                        Authentication authentication) {
        return userManagementService.changePassword(authentication.getName(), request);
    }
}
