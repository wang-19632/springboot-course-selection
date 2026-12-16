package com.example.booking.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SelectionWindowDTO {
    @NotNull
    private LocalDateTime open;
    @NotNull
    private LocalDateTime close;
}
