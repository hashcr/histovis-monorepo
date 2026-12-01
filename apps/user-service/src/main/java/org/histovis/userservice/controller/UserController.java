package org.histovis.userservice.controller;

import jakarta.validation.Valid;
import org.histovis.userservice.dto.*;
import org.histovis.userservice.service.UserManagementService;
import org.histovis.userservice.utils.Constants;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(Constants.USERS_BASE_URL)
public class UserController {

    private final UserManagementService userManagementService;

    public UserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public UserPageResponse listUsers(
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false, defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return userManagementService.listUsers(active, search, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUserDto createUser(@RequestBody @Valid CreateUserRequest request) {
        return userManagementService.createUser(request);
    }

    @PutMapping("/{id}")
    public AdminUserDto updateUser(@PathVariable Long id,
                                   @RequestBody @Valid UpdateUserRequest request,
                                   Authentication authentication) {
        return userManagementService.updateUser(id, request, authentication != null ? authentication.getName() : null);
    }

    @PostMapping("/{id}/reset-password")
    public AdminUserDto resetPassword(@PathVariable Long id) {
        return userManagementService.resetPassword(id);
    }

    @PostMapping(value = "/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BatchUploadResponse batchUpload(@RequestPart("file") MultipartFile file) {
        return userManagementService.importUsersFromCsv(file);
    }
}
