package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.id.k3.familytree.user.AppUser;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

class PasswordChangeRequiredFilterTest {

    private final PasswordChangeRequiredFilter filter = new PasswordChangeRequiredFilter(new ObjectMapper());

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void blocksProtectedEndpointsWith403WhenPasswordChangeRequired() throws Exception {
        setPrincipal(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/persons/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getContentAsString()).contains("PASSWORD_CHANGE_REQUIRED");
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void allowsChangePasswordAndMeWhenPasswordChangeRequired() throws Exception {
        setPrincipal(true);

        MockHttpServletRequest changePwd = new MockHttpServletRequest("POST", "/auth/change-password");
        MockHttpServletResponse changeResp = new MockHttpServletResponse();
        FilterChain chain1 = mock(FilterChain.class);
        filter.doFilter(changePwd, changeResp, chain1);
        verify(chain1).doFilter(changePwd, changeResp);

        MockHttpServletRequest meReq = new MockHttpServletRequest("GET", "/auth/me");
        MockHttpServletResponse meResp = new MockHttpServletResponse();
        FilterChain chain2 = mock(FilterChain.class);
        filter.doFilter(meReq, meResp, chain2);
        verify(chain2).doFilter(meReq, meResp);
    }

    @Test
    void allowsAllEndpointsWhenPasswordChangeNotRequired() throws Exception {
        setPrincipal(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/persons/1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    private void setPrincipal(boolean mustChangePassword) {
        AppUser user = new AppUser("alice", "hash", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setMustChangePassword(mustChangePassword);
        AppUserDetails principal = AppUserDetails.withoutActiveFamily(user);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, principal.getAuthorities()));
    }
}
