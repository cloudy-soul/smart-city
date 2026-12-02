package com.smartcity.controller;

import com.smartcity.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account/password-reset")
public class PasswordResetController {
    public record ResetRequest(@NotBlank @Email @Size(max = 255) String email) {}
    public record ResetConfirmation(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
                                    @NotBlank @Size(min = 12, max = 128) String newPassword) {}
    public record ResetReceipt(String message) {}

    private final AuthService auth;

    public PasswordResetController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResetReceipt request(@Valid @RequestBody ResetRequest body) {
        auth.requestPasswordReset(body.email());
        return new ResetReceipt("If an account exists for that address, a reset code will be sent.");
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody ResetConfirmation body) {
        auth.resetPassword(body.token(), body.newPassword());
    }
}
