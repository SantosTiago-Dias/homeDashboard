package com.example.homedashboard.service;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** Something running in the homelab: a link to open, plus an address to check. */
@Entity
public class LabService {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String url;
    private String checkUrl;
    private String category;
    private String description;

    protected LabService() {
    }

    LabService(ServiceForm form) {
        update(form);
    }

    final void update(ServiceForm form) {
        name = form.name().trim();
        url = form.url().trim();
        checkUrl = blankToNull(form.checkUrl());
        category = form.category().trim();
        description = blankToNull(form.description());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** The address to check: the separate check address if there is one, otherwise the link itself. */
    public String addressToCheck() {
        return checkUrl != null ? checkUrl : url;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getUrl() {
        return url;
    }

    public String getCheckUrl() {
        return checkUrl;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }
}
