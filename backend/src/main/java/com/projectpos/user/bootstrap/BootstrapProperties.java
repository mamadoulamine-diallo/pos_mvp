package com.projectpos.user.bootstrap;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "pos.bootstrap.manager")
public record BootstrapProperties(

        @NotBlank
        @Pattern(regexp = "initialize|recover")
        String action,

        @Size(max = 150)
        String fullName,

        @Email
        @Size(max = 255)
        String email

) {
}
