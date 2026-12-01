package org.histovis.userservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserDto {
    private Long id;
    private String username;
    private String firstName;
    private String lastName;
    @JsonProperty("isAdmin")
    private boolean isAdmin;
    @JsonProperty("isActive")
    private boolean isActive;
    @JsonProperty("mustChangePassword")
    private boolean mustChangePassword;
}
