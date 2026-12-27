package com.luv2code.springbootlibrary;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spring Data REST endpoints need no login, so they must not allow writes. OPTIONS never changes data. */
@SpringBootTest
@AutoConfigureMockMvc
class DataRestReadOnlyTests {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @ValueSource(strings = {"books", "reviews", "messages", "payments", "checkouts", "histories"})
    void endpointsAreReadOnly(String resource) throws Exception {
        for (String url : new String[]{"/api/" + resource, "/api/" + resource + "/1"}) {
            String allow = mockMvc.perform(options(url))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getHeader(HttpHeaders.ALLOW);
            assertNotNull(allow);
            assertEquals(Set.of("GET", "HEAD", "OPTIONS"), Set.of(allow.split(",\\s*")), url);
        }
    }
}
