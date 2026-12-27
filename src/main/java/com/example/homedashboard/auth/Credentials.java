package com.example.homedashboard.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** BCrypt only accepts passwords up to 72 bytes, hence the upper limit. */
record Credentials(
        @NotNull(message = "Enter a username.")
        @Pattern(regexp = "[A-Za-z0-9._-]{3,40}",
                message = "Usernames need 3 to 40 letters, numbers, dots, dashes or underscores.")
        String username,
        @NotNull(message = PASSWORD_MESSAGE)
        @Size(min = 10, max = 72, message = PASSWORD_MESSAGE)
        @Pattern(regexp = "\\p{ASCII}*", message = "Use only unaccented letters, numbers and symbols in passwords.")
        String password) {

    static final String PASSWORD_MESSAGE = "Passwords need 10 to 72 characters.";
}
