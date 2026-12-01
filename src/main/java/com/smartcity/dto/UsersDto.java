package com.smartcity.dto;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/** Request/response body for Users. References are ids. */
public record UsersDto(
        Long id,
        @NotNull @Size(max = 255) String firstname,
        @NotNull @Size(max = 255) String lastname,
        @NotNull @Email @Size(max = 255) String email,
        @NotNull @Size(max = 255) String phone,
        @NotNull @Size(max = 255) String country,
        @NotNull @Size(max = 255) String city,
        @NotNull @Size(max = 255) String region,
        @NotNull @Size(max = 255) String address,
        @NotNull @Size(max = 255) String nationality,
        @NotNull LocalDate birthday,
        @NotNull @Size(max = 255) String zipcode,
        @NotNull @Size(max = 255) String nationalID,
        @NotNull @Size(max = 255) String userCode,
        @Positive Long studentsId,
        @Positive Long adminId,
        @Positive Long onlineSessionId,
        List<Long> bookingsIds,
        List<Long> jobApplicationsIds,
        @Positive Long touristsId) {
}
