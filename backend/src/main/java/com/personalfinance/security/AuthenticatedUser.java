package com.personalfinance.security;

import com.personalfinance.model.User;
import com.personalfinance.service.UserIdentityService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedUser {
    private final UserIdentityService identities;

    public AuthenticatedUser(UserIdentityService identities) {
        this.identities = identities;
    }

    static String passwordProvider(UserDetails principal) {
        return principal.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_JUDGE")) ? "competition" : "local";
    }

    public User current() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()) {
            if (authentication.getPrincipal() instanceof OidcUser oidc) {
                return identities.find("google", oidc.getSubject());
            }
            if (authentication.getPrincipal() instanceof UserDetails local) {
                return identities.find(passwordProvider(local), local.getUsername());
            }
        }
        throw new IllegalStateException("Authenticated identity is unavailable.");
    }

    public long id() {
        return current().getId();
    }
}
