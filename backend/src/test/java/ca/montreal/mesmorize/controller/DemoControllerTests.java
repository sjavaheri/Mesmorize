package ca.montreal.mesmorize.controller;

import static ca.montreal.mesmorize.util.CsrfTestUtil.csrfToken;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests that the demo endpoint only exists with the dev profile. Its behaviour is tested in
 * {@code SecurityConfigurationTests}, which uses the dev profile
 */
@SpringBootTest
@AutoConfigureMockMvc
public class DemoControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    public void demoEndpointDoesNotExistOutsideTheDevProfile() throws Exception {
        mockMvc.perform(get("/demo").with(user("demo.user@mail.com").authorities(new SimpleGrantedAuthority("User"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/demo")
                        .with(user("demo.user@mail.com").authorities(new SimpleGrantedAuthority("User")))
                        .with(csrfToken()))
                .andExpect(status().isNotFound());
    }
}
