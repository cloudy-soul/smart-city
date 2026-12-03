package com.smartcity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class AccountDtos {
    private AccountDtos() {}

    public record Credentials(@NotBlank @Email @Size(max = 255) String email,
                              @NotBlank @Size(max = 128) String password) {}
    public record Registration(@NotBlank @Size(max = 120) String name, @NotBlank @Email @Size(max = 255) String email,
                               @NotBlank @Size(min = 12, max = 128) String password, boolean student) {}
    public record Profile(String name, String email, boolean student, boolean admin,
                          String phone, String country, String city, String region, String address,
                          String nationality, LocalDate birthday, String zipcode, boolean employer, boolean superAdmin) {}
    public record ProfileEdit(@NotBlank @Size(max = 120) String name, @NotBlank @Email @Size(max = 255) String email,
                              boolean student, @Size(max = 255) String phone, @Size(max = 255) String country,
                              @Size(max = 255) String city, @Size(max = 255) String region,
                              @Size(max = 255) String address, @Size(max = 255) String nationality,
                              @Past LocalDate birthday, @Size(max = 255) String zipcode,
                              @Size(max = 128) String currentPassword) {}
    public record PasswordChange(@NotBlank @Size(max = 128) String currentPassword,
                                 @NotBlank @Size(min = 12, max = 128) String newPassword) {}

}
