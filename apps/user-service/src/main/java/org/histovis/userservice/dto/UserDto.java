package org.histovis.userservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserDto {
    private String username;
    private String firstName;
    private String lastName;
    @JsonProperty("isAdmin")
    private boolean isAdmin;
    @JsonProperty("mustChangePassword")
    private boolean mustChangePassword;
    private String token;
}
