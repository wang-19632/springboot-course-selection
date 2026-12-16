package com.example.booking.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserStatusDTO {
    @NotNull(message = "只能是0或者1")
    private Integer status;
}
