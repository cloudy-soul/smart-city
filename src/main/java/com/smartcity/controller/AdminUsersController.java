package com.smartcity.controller;

import com.smartcity.entity.Admin;
import com.smartcity.entity.Users;
import com.smartcity.exception.NotFoundException;
import com.smartcity.repository.AdminRepository;
import com.smartcity.repository.UsersRepository;
import com.smartcity.service.CurrentResident;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AdminUsersController {

    public record UserRole(Long id, String name, String email, boolean admin) {}
    public record Bootstrap(@NotBlank @Size(max = 256) String token) {}

    private final UsersRepository users;
    private final AdminRepository admins;
    private final CurrentResident resident;
    private final JdbcTemplate jdbc;
    private final String bootstrapToken;

    public AdminUsersController(UsersRepository users, AdminRepository admins, CurrentResident resident,
                                JdbcTemplate jdbc, @Value("${ATLAS_ADMIN_BOOTSTRAP_TOKEN:}") String bootstrapToken) {
        this.users = users;
        this.admins = admins;
        this.resident = resident;
        this.jdbc = jdbc;
        this.bootstrapToken = bootstrapToken;
    }

    @GetMapping("/admin-users")
    @Transactional(readOnly = true)
    public List<UserRole> accounts() {
        resident.requireAdmin();
        return users.findAll().stream().filter(this::canSignIn).map(this::role).toList();
    }

    @PostMapping("/admin-users/{id}/grant")
    @Transactional
    public UserRole grant(@PathVariable Long id) {
        resident.requireAdmin();
        return grantTo(id);
    }

    @PostMapping("/account/bootstrap-admin")
    @Transactional
    public UserRole bootstrap(@Valid @RequestBody Bootstrap input) {
        Users user = resident.require();
        if (bootstrapToken.length() < 32 || !MessageDigest.isEqual(bootstrapToken.getBytes(StandardCharsets.UTF_8),
                input.token().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid setup token is required.");
        }
        jdbc.execute("LOCK TABLE admins IN SHARE ROW EXCLUSIVE MODE");
        if (users.existsByAdminIsNotNull()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An administrator already exists.");
        }
        return grantTo(user.getId());
    }

    private UserRole grantTo(Long id) {
        Users account = users.lockById(id).filter(this::canSignIn)
                .orElseThrow(() -> new NotFoundException("Registered account not found."));
        if (account.getAdmin() == null) {
            account.setAdmin(admins.save(new Admin(1, account.getId())));
        }
        return role(account);
    }

    private boolean canSignIn(Users user) {
        return user.getAccount() != null && user.getAccount().getPasswordHash() != null;
    }

    private UserRole role(Users user) {
        return new UserRole(user.getId(), (user.getFirstname()+" "+user.getLastname()).strip(),
                user.getEmail(), user.getAdmin() != null);
    }
}
