package com.example.booking.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class UserRoleDTO {
    @NotBlank
    private String role;
}
