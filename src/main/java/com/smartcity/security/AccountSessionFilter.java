package com.smartcity.security;

import com.smartcity.repository.UsersRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Revalidates session credentials and roles against the account on each API request. */
public final class AccountSessionFilter extends OncePerRequestFilter {
    private final UsersRepository users;
    private final TabSecurityContextRepository contexts;

    public AccountSessionFilter(UsersRepository users, TabSecurityContextRepository contexts) {
        this.users = users;
        this.contexts = contexts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/") && !request.getRequestURI()
                .startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            var user = users.findById(principal.id()).orElse(null);
            if (user == null || user.getCredentialVersion() != principal.credentialVersion()
                    || user.getAccount() == null || user.getAccount().getPasswordHash() == null) {
                contexts.clear(request, response);
                SecurityContextHolder.clearContext();
            } else {
                var updated = AccountPrincipal.authentication(user);
                if (!updated.getAuthorities().equals(authentication.getAuthorities())) {
                    var refreshed = SecurityContextHolder.createEmptyContext();
                    refreshed.setAuthentication(updated);
                    SecurityContextHolder.setContext(refreshed);
                }
            }
        }
        chain.doFilter(request, response);
    }
}
