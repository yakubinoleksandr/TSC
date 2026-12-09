package ua.kpi.expenses.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void liveReturnsAliveWithUtcTimestamp() throws Exception {
        String body = mockMvc.perform(get("/healthz/live"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("alive"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.database").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertFresh(JsonPath.read(body, "$.timestamp"));
    }

    @Test
    void readyReturnsReadyWithDatabaseInfo() throws Exception {
        String body = mockMvc.perform(get("/healthz/ready"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("ready"))
                .andExpect(jsonPath("$.database").value("not_connected_yet"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andReturn().getResponse().getContentAsString();

        assertFresh(JsonPath.read(body, "$.timestamp"));
    }

    private static void assertFresh(String timestamp) {
        assertThat(timestamp).endsWith("Z");
        Instant parsed = Instant.parse(timestamp);
        assertThat(Duration.between(parsed, Instant.now()).abs()).isLessThan(Duration.ofSeconds(10));
    }
}
