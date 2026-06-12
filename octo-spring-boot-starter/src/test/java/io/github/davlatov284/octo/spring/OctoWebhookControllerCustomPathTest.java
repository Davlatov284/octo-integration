package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.spring.app.TestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = TestApplication.class,
        properties = {"octo.shop-id=123", "octo.secret=s3cret", "octo.webhook.path=/custom/octo"})
@AutoConfigureMockMvc
class OctoWebhookControllerCustomPathTest {

    @Autowired
    MockMvc mvc;

    @Test
    void mapsToConfiguredPath() throws Exception {
        mvc.perform(post("/custom/octo").contentType("application/json").content("{}"))
                .andExpect(status().is(501)); // no handler bean here; 501 proves the mapping works
        mvc.perform(post("/api/octo/callback").contentType("application/json").content("{}"))
                .andExpect(status().isNotFound());
    }
}
