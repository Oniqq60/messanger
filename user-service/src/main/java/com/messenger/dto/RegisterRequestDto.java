package com.messenger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class RegisterRequestDto {

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^\\+?[1-9]\\d{1,14}$")
    private String phone;

    @Pattern(
            regexp = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$|^$",  // разрешаем пустую строку
            message = "Invalid email format"
    )
    private String email;

    @NotBlank
    private String username;

    @NotBlank
    private String password;

    // БЕЗ @NotBlank — могут быть null!
    private String userAgent;
    private String ipAddress;
}
