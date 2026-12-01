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

    public AccountSessionFilter(UsersRepository users) {
        this.users = users;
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
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                SecurityContextHolder.clearContext();
            } else if ((user.getAdmin() != null) != authentication.getAuthorities().stream()
                    .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))) {
                var refreshed = SecurityContextHolder.createEmptyContext();
                refreshed.setAuthentication(AccountPrincipal.authentication(user));
                SecurityContextHolder.setContext(refreshed);
            }
        }
        chain.doFilter(request, response);
    }
}
