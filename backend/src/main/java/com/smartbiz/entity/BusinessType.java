package com.smartbiz.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum BusinessType {
    BAKERY,
    STATIONERY;

    @JsonCreator
    public static BusinessType fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return BusinessType.valueOf(value.trim().toUpperCase());
    }

    public String dashboardPathSegment() {
        return name().toLowerCase();
    }
}
