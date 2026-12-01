package com.smartcity.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum ApplicationStatus {
    PENDING,
    ACCEPTED,
    REJECTED;

    @JsonCreator
    public static ApplicationStatus fromJson(String value) {
        return valueOf(value);
    }
}
