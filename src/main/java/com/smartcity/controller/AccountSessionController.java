package com.smartcity.controller;

import com.smartcity.dto.AccountDtos.Credentials;
import com.smartcity.dto.AccountDtos.PasswordChange;
import com.smartcity.dto.AccountDtos.Profile;
import com.smartcity.dto.AccountDtos.ProfileEdit;
import com.smartcity.dto.AccountDtos.Registration;
import com.smartcity.service.AccountService;
import com.smartcity.service.AccountService.SessionUpdate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountSessionController {

    private final AccountService accounts;
    private final HttpServletRequest request;
    private final HttpServletResponse response;
    private final HttpSessionSecurityContextRepository contexts;

    public AccountSessionController(AccountService accounts, HttpServletRequest request, HttpServletResponse response,
                                    HttpSessionSecurityContextRepository contexts) {
        this.accounts = accounts;
        this.request = request;
        this.response = response;
        this.contexts = contexts;
    }

    public record Csrf(String headerName, String token) {}

    @GetMapping("/csrf")
    public Csrf csrf(CsrfToken token) {
        return new Csrf(token.getHeaderName(), token.getToken());
    }

    @GetMapping
    public Profile account() {
        return accounts.profile();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration body) {
        return applySession(accounts.register(body));
    }

    @PostMapping("/signin")
    public Profile signin(@Valid @RequestBody Credentials body) {
        return applySession(accounts.signin(body));
    }

    @PutMapping
    public Profile edit(@Valid @RequestBody ProfileEdit body) {
        return applySession(accounts.edit(body));
    }

    @PutMapping("/password")
    public Profile changePassword(@Valid @RequestBody PasswordChange body) {
        return applySession(accounts.changePassword(body));
    }

    @PostMapping("/signout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void signout() {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
    }

    private Profile applySession(SessionUpdate update) {
        if (update.authentication() == null) {
            return update.profile();
        }
        var oldSession = request.getSession(false);
        if (oldSession != null) oldSession.invalidate();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(update.authentication());
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        return update.profile();
    }
}
