package com.id.k3.familytree.security;

import com.id.k3.familytree.security.JwtTokenService.IssuedToken;
import com.id.k3.familytree.security.dto.AuthTokenResponse;
import com.id.k3.familytree.security.dto.LoginRequest;
import com.id.k3.familytree.user.UserService;
import com.id.k3.familytree.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for JWT login and retrieving the authenticated user's profile.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication", description = "JWT login and current user profile")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;
    private final UserService userService;

    @PostMapping("/login")
    @Operation(summary = "Authenticate and issue a JWT access token")
    @SecurityRequirements
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        String normalizedUsername = request.username().trim().toLowerCase(Locale.ROOT);
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(normalizedUsername, request.password()));

        AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
        IssuedToken issued = jwtTokenService.issueToken(principal);

        return ResponseEntity.ok(new AuthTokenResponse(
                issued.tokenValue(),
                "Bearer",
                issued.expiresInSeconds(),
                principal.getUsername(),
                principal.getRole(),
                issued.authorities()));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user's profile and module access")
    public ResponseEntity<UserResponse> currentUser(Authentication authentication) {
        return ResponseEntity.ok(userService.getByUsername(authentication.getName()));
    }
}
