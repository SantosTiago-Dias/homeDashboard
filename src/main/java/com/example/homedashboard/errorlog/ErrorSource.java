package com.example.homedashboard.errorlog;

public enum ErrorSource {
    /** A service on the dashboard went offline. */
    SERVICE,
    /** The internet could not be reached. */
    INTERNET,
    /** The Windows event log. No longer collected, but older entries may still be stored. */
    COMPUTER,
    /** The dashboard's own backend. */
    DASHBOARD
}
