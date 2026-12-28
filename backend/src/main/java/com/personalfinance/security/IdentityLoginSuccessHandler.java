package com.personalfinance.security;

import com.personalfinance.service.UserIdentityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;

@Component
public class IdentityLoginSuccessHandler implements AuthenticationSuccessHandler {
    private final UserIdentityService identities;
    private final HandlerExceptionResolver errors;

    public IdentityLoginSuccessHandler(UserIdentityService identities,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        this.identities = identities;
        this.errors = errors;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        try {
            if (authentication.getPrincipal() instanceof OidcUser oidc) {
                String name = oidc.getFullName();
                identities.provision("google", oidc.getSubject(),
                        name == null || name.isBlank() ? "Finventory user" : name,
                        Boolean.TRUE.equals(oidc.getEmailVerified()) ? oidc.getEmail() : null);
            } else if (authentication.getPrincipal() instanceof UserDetails local) {
                String username = local.getUsername();
                String provider = AuthenticatedUser.passwordProvider(local);
                String displayName = switch (username) {
                    case "demo-one" -> "Demo One";
                    case "demo-two" -> "Demo Two";
                    default -> "Competition Judge";
                };
                identities.provision(provider, username, displayName, null);
                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                return;
            } else {
                throw new IllegalStateException("Unsupported authenticated identity.");
            }
        } catch (RuntimeException failure) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
            errors.resolveException(request, response, null, failure);
            return;
        }
        response.sendRedirect("/");
    }
}
