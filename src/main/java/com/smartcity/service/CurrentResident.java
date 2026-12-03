package com.smartcity.service;

import com.smartcity.entity.Users;
import com.smartcity.entity.Job;
import com.smartcity.enums.Role;
import com.smartcity.repository.UsersRepository;
import com.smartcity.security.AccountPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CurrentResident {

    private final UsersRepository users;
    private final JdbcTemplate jdbc;

    public CurrentResident(UsersRepository users, JdbcTemplate jdbc) {
        this.users = users;
        this.jdbc = jdbc;
    }

    public Users find() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AccountPrincipal principal)) return null;
        return users.findById(principal.id())
                .filter(user -> user.getCredentialVersion() == principal.credentialVersion()).orElse(null);
    }

    public Users require() {
        Users user = find();
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue.");
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            jdbc.queryForObject("select set_config('smartcity.workflow_actor', ?, true)", String.class, "account:" + user.getId());
        }
        return user;
    }

    public Users requireAdmin() {
        Users user = require();
        if (!user.isAdministrator()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required.");
        }
        return user;
    }

    public Users requireSuperAdmin() {
        Users user = require();
        if (!user.hasRole(Role.ROLE_SUPER_ADMIN)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Super administrator access required.");
        }
        return user;
    }

    public Users requireJobReviewer() {
        Users user = require();
        if (!user.hasRole(Role.ROLE_SUPER_ADMIN) && !user.hasRole(Role.ROLE_EMPLOYER)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Employer or super administrator access required.");
        }
        return user;
    }

    public boolean canManageJob(Users user, Job job) {
        return user.hasRole(Role.ROLE_SUPER_ADMIN) || (user.hasRole(Role.ROLE_EMPLOYER)
                && job != null && job.getEmployer() != null && user.getId().equals(job.getEmployer().getId()));
    }

    public void requireJobAccess(Users user, Job job) {
        if (!canManageJob(user, job)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This job is assigned to another employer.");
        }
    }

    public Users requireStudent() {
        Users user = require();
        if (!user.isActiveStudent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A student account is required to manage CVs or apply.");
        }
        return user;
    }
}
