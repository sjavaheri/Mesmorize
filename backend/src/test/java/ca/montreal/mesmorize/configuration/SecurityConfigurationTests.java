package ca.montreal.mesmorize.configuration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests that endpoints require authentication and that {@code @PreAuthorize} is enforced
 */
@SpringBootTest
@AutoConfigureMockMvc
public class SecurityConfigurationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    public void requestWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/demo")).andExpect(status().isUnauthorized());
    }

    @Test
    public void tokenWithoutUserAuthorityIsForbidden() throws Exception {
        mockMvc.perform(get("/demo").with(jwt().authorities(new SimpleGrantedAuthority("Server"))))
                .andExpect(status().isForbidden());
    }

    @Test
    public void tokenWithUserAuthorityReachesTheEndpoint() throws Exception {
        // the demo endpoint always answers 418 once a request gets past @PreAuthorize
        mockMvc.perform(get("/demo").with(jwt().authorities(new SimpleGrantedAuthority("User"))))
                .andExpect(status().isIAmATeapot());
    }
}
