package com.example.homedashboard.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sign-in and sign-out themselves (/api/auth/login, /api/auth/logout) are handled by Spring Security. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    record CurrentUser(String username, boolean admin) {
    }

    record AuthState(boolean setupRequired, CurrentUser user) {
    }

    record PasswordChange(
            @NotNull(message = "Enter your current password.") String currentPassword,
            @NotNull(message = Credentials.PASSWORD_MESSAGE)
            @Size(min = 10, max = 72, message = Credentials.PASSWORD_MESSAGE)
            @Pattern(regexp = "\\p{ASCII}*", message = "Use only unaccented letters, numbers and symbols in passwords.")
            String newPassword) {
    }

    private final UserService users;

    AuthController(UserService users) {
        this.users = users;
    }

    @GetMapping("/state")
    AuthState state(@AuthenticationPrincipal UserDetails user) {
        if (user == null) {
            return new AuthState(users.isSetupRequired(), null);
        }
        boolean admin = user.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return new AuthState(false, new CurrentUser(user.getUsername(), admin));
    }

    @PostMapping("/setup")
    @ResponseStatus(HttpStatus.CREATED)
    void setup(@Valid @RequestBody Credentials credentials) {
        users.createFirstAdmin(credentials.username(), credentials.password());
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@Valid @RequestBody PasswordChange change, @AuthenticationPrincipal UserDetails user) {
        users.changePassword(user.getUsername(), change.currentPassword(), change.newPassword());
    }
}
