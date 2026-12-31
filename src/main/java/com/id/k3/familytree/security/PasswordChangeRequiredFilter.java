package com.id.k3.familytree.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Restricts authenticated users with {@code mustChangePassword == true} to only
 * {@code POST /auth/change-password} and {@code GET /auth/me} until they rotate their password.
 */
@RequiredArgsConstructor
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AppUserDetails userDetails
                && userDetails.isMustChangePassword()
                && !isAllowedWhenPasswordChangeRequired(request)) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.FORBIDDEN, "Password change is required before accessing this resource");
            problem.setTitle("Password Change Required");
            problem.setInstance(URI.create(request.getRequestURI()));
            problem.setProperty("code", "PASSWORD_CHANGE_REQUIRED");
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), problem);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAllowedWhenPasswordChangeRequired(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return (HttpMethod.POST.matches(method) && "/auth/change-password".equals(path))
                || (HttpMethod.GET.matches(method) && "/auth/me".equals(path))
                || (HttpMethod.POST.matches(method) && "/auth/login".equals(path));
    }
}
