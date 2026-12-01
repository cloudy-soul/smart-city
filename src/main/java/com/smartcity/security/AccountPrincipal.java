package com.smartcity.security;

import com.smartcity.entity.Users;
import java.io.Serializable;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public record AccountPrincipal(Long id, int credentialVersion) implements Serializable {

    public static Authentication authentication(Users user) {
        var principal = new AccountPrincipal(user.getId(), user.getCredentialVersion());
        var roles = user.getAdmin() == null
                ? List.of(new SimpleGrantedAuthority("ROLE_USER"))
                : List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN"));
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, roles);
    }
}
