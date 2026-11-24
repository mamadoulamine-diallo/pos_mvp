
package com.projectpos.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(

        @NotNull
        Integer userId,

        @NotBlank
        @Pattern(regexp = "\\d{4}")
        String pinCode

) {
}
