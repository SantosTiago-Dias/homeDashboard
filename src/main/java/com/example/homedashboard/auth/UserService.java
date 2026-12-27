package com.example.homedashboard.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class UserService implements UserDetailsService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final SessionRegistry sessions;

    UserService(AppUserRepository users, PasswordEncoder passwordEncoder, SessionRegistry sessions) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        AppUser user = users.findByUsername(normalize(username))
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
        return User.withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())
                .build();
    }

    public boolean isSetupRequired() {
        return users.count() == 0;
    }

    /** Synchronized so two simultaneous requests cannot both create the first administrator. */
    public synchronized void createFirstAdmin(String username, String password) {
        if (!isSetupRequired()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Setup is already done. Sign in instead.");
        }
        create(username, password, Role.ADMIN);
    }

    public synchronized AppUser create(String username, String password, Role role) {
        String name = normalize(username);
        if (users.existsByUsername(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is already taken.");
        }
        return users.save(new AppUser(name, passwordEncoder.encode(password), role));
    }

    public List<AppUser> list() {
        return users.findAllByOrderByUsername();
    }

    public void changePassword(String username, String currentPassword, String newPassword) {
        AppUser user = users.findByUsername(username).orElseThrow();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The current password is wrong.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        users.save(user);
    }

    public void delete(long id, String requestedBy) {
        AppUser user = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That person no longer exists."));
        if (user.getUsername().equals(requestedBy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot remove your own account.");
        }
        users.delete(user);
        signOutEverywhere(user.getUsername());
    }

    private void signOutEverywhere(String username) {
        sessions.getAllPrincipals().stream()
                .filter(principal -> principal instanceof UserDetails details && details.getUsername().equals(username))
                .flatMap(principal -> sessions.getAllSessions(principal, false).stream())
                .forEach(SessionInformation::expireNow);
    }

    private static String normalize(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
