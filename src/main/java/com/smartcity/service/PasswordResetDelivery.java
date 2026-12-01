package com.smartcity.service;

/** Receives a reset credential after commit. The local test adapter is supplied by the test suite. */
@FunctionalInterface
public interface PasswordResetDelivery {
    void deliver(String email, String token);
}
