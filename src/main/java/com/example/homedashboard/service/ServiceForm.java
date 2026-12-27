package com.example.homedashboard.service;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.net.URI;
import java.util.Set;

record ServiceForm(
        @NotBlank(message = "Enter a name.")
        @Size(max = 60, message = "Names can have up to 60 characters.")
        String name,
        @NotBlank(message = "Enter the link to open.")
        @Size(max = 500, message = "Links can have up to 500 characters.")
        String url,
        @Size(max = 500, message = "Check addresses can have up to 500 characters.")
        String checkUrl,
        @NotBlank(message = "Enter a group.")
        @Size(max = 40, message = "Group names can have up to 40 characters.")
        String category,
        @Size(max = 140, message = "Descriptions can have up to 140 characters.")
        String description) {

    /** Only web links: anything else (such as javascript:) would run in the browser when clicked. */
    @AssertTrue(message = "The link must start with http:// or https://.")
    boolean isUrlValid() {
        return url == null || url.isBlank() || hasScheme(url, Set.of("http", "https"));
    }

    @AssertTrue(message = "The check address must look like http://host, https://host or tcp://host:port.")
    boolean isCheckUrlValid() {
        return checkUrl == null || checkUrl.isBlank() || hasScheme(checkUrl, Set.of("http", "https", "tcp"));
    }

    private static boolean hasScheme(String value, Set<String> schemes) {
        try {
            URI uri = URI.create(value.trim());
            return uri.getScheme() != null
                    && schemes.contains(uri.getScheme().toLowerCase())
                    && uri.getHost() != null
                    && uri.getPort() <= 65535
                    && (!uri.getScheme().equalsIgnoreCase("tcp") || uri.getPort() > 0);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
