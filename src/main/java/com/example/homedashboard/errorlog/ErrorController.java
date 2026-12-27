package com.example.homedashboard.errorlog;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Administrators only: error details can reveal how things are set up. */
@RestController
@RequestMapping("/api/errors")
@PreAuthorize("hasRole('ADMIN')")
class ErrorController {

    private final ErrorLog errors;

    ErrorController(ErrorLog errors) {
        this.errors = errors;
    }

    @GetMapping
    List<ErrorLog.Entry> list() {
        return errors.latest(300);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear() {
        errors.clear();
    }
}
