package com.smartcity.security;

import com.smartcity.entity.Users;
import java.io.Serializable;
import com.smartcity.enums.Role;
import java.util.ArrayList;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public record AccountPrincipal(Long id, int credentialVersion) implements Serializable {

    public static Authentication authentication(Users user) {
        var principal = new AccountPrincipal(user.getId(), user.getCredentialVersion());
        var roles = new ArrayList<SimpleGrantedAuthority>();
        roles.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (user.isAdministrator()) roles.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        for (var role : new Role[]{Role.ROLE_EMPLOYER, Role.ROLE_SUPER_ADMIN}) {
            if (user.hasRole(role)) roles.add(new SimpleGrantedAuthority(role.name()));
        }
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, roles);
    }
}
