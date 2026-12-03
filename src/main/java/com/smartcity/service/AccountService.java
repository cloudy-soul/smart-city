package com.smartcity.service;

import com.smartcity.dto.AccountDtos.Credentials;
import com.smartcity.dto.AccountDtos.PasswordChange;
import com.smartcity.dto.AccountDtos.Profile;
import com.smartcity.dto.AccountDtos.ProfileEdit;
import com.smartcity.dto.AccountDtos.Registration;
import com.smartcity.entity.Account;
import com.smartcity.entity.Students;
import com.smartcity.entity.Users;
import com.smartcity.repository.StudentsRepository;
import com.smartcity.repository.UsersRepository;
import com.smartcity.security.AccountPrincipal;
import com.smartcity.security.PasswordEncoder;
import jakarta.persistence.EntityManager;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {

    public record SessionUpdate(Profile profile, Authentication authentication) {}

    private final PasswordEncoder passwords;
    private final String dummyPasswordHash;
    private final CurrentResident resident;
    private final UsersRepository users;
    private final StudentsRepository students;
    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;

    public AccountService(CurrentResident resident, UsersRepository users, StudentsRepository students,
                          JdbcTemplate jdbc, EntityManager entityManager, PasswordEncoder passwords) {
        this.resident = resident;
        this.users = users;
        this.students = students;
        this.jdbc = jdbc;
        this.entityManager = entityManager;
        this.passwords = passwords;
        this.dummyPasswordHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public Profile profile() {
        return profile(resident.require());
    }

    @Transactional
    public SessionUpdate register(Registration body) {
        String email = body.email().strip().toLowerCase(Locale.ROOT);
        String token = UUID.randomUUID().toString();
        Users user = new Users(body.name().strip(), "", email, "", "", "", "", "", "", null, "", "", token,
                new Account(email, passwords.encode(body.password())));
        setStudent(user, body.student());
        return renewSession(users.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public SessionUpdate signin(Credentials body) {
        Users user = users.findFirstByAccountUsername(body.email().strip().toLowerCase(Locale.ROOT)).orElse(null);
        String hash = user == null ? null : user.getAccount().getPasswordHash();
        boolean verified = passwords.matches(body.password(), hash == null ? dummyPasswordHash : hash);
        if (hash == null || !verified) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
        }
        return renewSession(user);
    }

    @Transactional
    public SessionUpdate edit(ProfileEdit body) {
        Users user = lockAccount();
        String email = body.email().strip().toLowerCase(Locale.ROOT);
        boolean emailChanged = !email.equals(user.getEmail());
        if (emailChanged) {
            requirePassword(user, body.currentPassword());
            user.getAccount().setUsername(email);
            user.setEmail(email);
            user.invalidateCredentials();
        }
        if (!body.name().strip().equals(profile(user).name())) {
            user.setFirstname(body.name().strip());
            user.setLastname("");
        }
        user.setPhone(text(body.phone()));
        user.setCountry(text(body.country()));
        user.setCity(text(body.city()));
        user.setRegion(text(body.region()));
        user.setAddress(text(body.address()));
        user.setNationality(text(body.nationality()));
        user.setBirthday(body.birthday());
        user.setZipcode(text(body.zipcode()));
        setStudent(user, body.student());
        users.flush();
        return emailChanged ? renewSession(user) : new SessionUpdate(profile(user), null);
    }

    @Transactional
    public SessionUpdate changePassword(PasswordChange body) {
        Users user = lockAccount();
        requirePassword(user, body.currentPassword());
        user.getAccount().setPasswordHash(passwords.encode(body.newPassword()));
        user.invalidateCredentials();
        users.flush();
        return renewSession(user);
    }

    private Users lockAccount() {
        Users current = resident.require();
        int version = current.getCredentialVersion();
        Users locked = users.lockById(current.getId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        // The account may already be in Hibernate's persistence context.
        entityManager.refresh(locked);
        if (version != locked.getCredentialVersion()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again.");
        }
        return locked;
    }

    private void requirePassword(Users user, String supplied) {
        if (supplied == null || user.getAccount() == null || user.getAccount().getPasswordHash() == null
                || !passwords.matches(supplied, user.getAccount().getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The current password is incorrect.");
        }
    }

    private void setStudent(Users user, boolean active) {
        if (active && user.getStudents() == null) {
            var id = jdbc.queryForObject("select nextval('atlas_student_number')", Long.class);
            user.setStudents(students.save(new Students(id, null)));
        }
        user.setStudentActive(active);
    }

    private String text(String value) {
        return value == null ? "" : value.strip();
    }

    private SessionUpdate renewSession(Users user) {
        return new SessionUpdate(profile(user), AccountPrincipal.authentication(user));
    }

    private Profile profile(Users user) {
        return new Profile((user.getFirstname() + " " + user.getLastname()).strip(), user.getEmail(),
                user.isActiveStudent(), user.isAdministrator(), user.getPhone(), user.getCountry(),
                user.getCity(), user.getRegion(), user.getAddress(), user.getNationality(), user.getBirthday(), user.getZipcode(),
                user.hasRole(com.smartcity.enums.Role.ROLE_EMPLOYER), user.hasRole(com.smartcity.enums.Role.ROLE_SUPER_ADMIN));
    }

}
