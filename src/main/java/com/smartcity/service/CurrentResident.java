package com.smartcity.service;

import com.smartcity.entity.Users;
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
        if (user.getAdmin() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required.");
        }
        return user;
    }

    public Users requireStudent() {
        Users user = require();
        if (!user.isActiveStudent()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A student account is required to manage CVs or apply.");
        }
        return user;
    }
}
