package com.smartcity.controller;

import jakarta.validation.constraints.Positive;
import com.smartcity.entity.Admin;
import com.smartcity.entity.Users;
import com.smartcity.enums.Role;
import com.smartcity.exception.NotFoundException;
import com.smartcity.repository.AdminRepository;
import com.smartcity.repository.CompanyRepository;
import com.smartcity.repository.UsersRepository;
import com.smartcity.service.CurrentResident;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AdminUsersController {

    public record UserRole(Long id, String name, String email, boolean admin, boolean employer,
                           boolean superAdmin, Long employerCompanyId) {}
    public record EmployerGrant(@Positive Long companyId) {}

    public record Employer(Long id, String name) {}

    private final UsersRepository users;
    private final AdminRepository admins;
    private final CurrentResident resident;
    private final CompanyRepository companies;

    public AdminUsersController(UsersRepository users, AdminRepository admins, CurrentResident resident,
                                CompanyRepository companies) {
        this.users = users;
        this.admins = admins;
        this.resident = resident;
        this.companies = companies;
    }

    @GetMapping("/admin-users")
    @Transactional(readOnly = true)
    public List<UserRole> accounts() {
        resident.requireAdmin();
        return users.findAll().stream().filter(this::canSignIn).map(this::role).toList();
    }

    @GetMapping("/job-employers")
    @Transactional(readOnly = true)
    public List<Employer> employers() {
        resident.requireAdmin();
        return users.findAll().stream().filter(this::canSignIn).filter(user -> user.hasRole(Role.ROLE_EMPLOYER))
                .map(user -> new Employer(user.getId(), (user.getFirstname()+" "+user.getLastname()).strip())).toList();
    }

    @PostMapping("/admin-users/{id}/grant-employer")
    @Transactional
    public UserRole grantEmployer(@PathVariable @Positive Long id,
                                  @jakarta.validation.Valid @RequestBody(required = false) EmployerGrant grant) {
        resident.requireSuperAdmin();
        Users account = users.lockById(id).filter(this::canSignIn)
                .orElseThrow(() -> new NotFoundException("Registered account not found."));
        var company = grant == null || grant.companyId() == null ? null : companies.findById(grant.companyId())
                .orElseThrow(() -> new NotFoundException("Employer company not found."));
        account.grantEmployer(company);
        return role(account);
    }

    @PostMapping("/admin-users/{id}/grant")
    @Transactional
    public UserRole grant(@PathVariable @Positive Long id) {
        resident.requireAdmin();
        return grantTo(id);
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
                user.getEmail(), user.isAdministrator(), user.hasRole(Role.ROLE_EMPLOYER),
                user.hasRole(Role.ROLE_SUPER_ADMIN),
                user.getEmployerCompany() == null ? null : user.getEmployerCompany().getId());
    }
}
