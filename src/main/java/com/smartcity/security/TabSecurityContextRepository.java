package com.smartcity.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.regex.Pattern;
import org.springframework.security.core.context.DeferredSecurityContext;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

/** Keeps each browser tab's authentication in its own slot inside the HTTP session. */
public final class TabSecurityContextRepository implements SecurityContextRepository {
    public static final String TAB_HEADER = "X-Atlas-Tab";
    private static final Pattern TAB_ID = Pattern.compile("[a-f0-9]{32}");
    private final SecurityContextRepository unscoped = new HttpSessionSecurityContextRepository();
    private final SecurityContextRepository invalid = new NullSecurityContextRepository();

    public boolean isTabRequest(HttpServletRequest request) {
        return request.getHeader(TAB_HEADER) != null;
    }

    public boolean hasValidTab(HttpServletRequest request) {
        String tab = request.getHeader(TAB_HEADER);
        return tab != null && TAB_ID.matcher(tab).matches();
    }

    private SecurityContextRepository forRequest(HttpServletRequest request) {
        if (!isTabRequest(request)) return unscoped;
        if (!hasValidTab(request)) return invalid;
        var scoped = new HttpSessionSecurityContextRepository();
        scoped.setSpringSecurityContextKey(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
                + "." + request.getHeader(TAB_HEADER));
        return scoped;
    }

    @Override
    public DeferredSecurityContext loadDeferredContext(HttpServletRequest request) {
        return forRequest(request).loadDeferredContext(request);
    }

    @Override
    @SuppressWarnings("deprecation")
    public SecurityContext loadContext(HttpRequestResponseHolder holder) {
        return forRequest(holder.getRequest()).loadContext(holder);
    }

    @Override
    public boolean containsContext(HttpServletRequest request) {
        return forRequest(request).containsContext(request);
    }

    @Override
    public void saveContext(SecurityContext context, HttpServletRequest request, HttpServletResponse response) {
        forRequest(request).saveContext(context, request, response);
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        saveContext(SecurityContextHolder.createEmptyContext(), request, response);
    }
}
