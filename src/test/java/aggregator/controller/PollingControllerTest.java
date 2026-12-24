package aggregator.controller;

import aggregator.http.HttpService;
import aggregator.service.SchedulerService;
import com.google.gson.Gson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PollingControllerTest {
    @Autowired
    private MockMvc mvc_;

    @Autowired
    private SchedulerService scheduler_;

    @MockitoBean
    private HttpService httpService_;

    @TempDir
    Path tempDir_;

    @AfterEach
    void tearDown() {
        scheduler_.stop();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"n\": 0}",
            "{\"n\": -1}",
            "{\"t\": -1}",
            "{\"mode\": \"bad\"}",
            "{\"format\": \"xml\"}",
            "{\"apis\": [\"unknown\"]}",
            "{\"apis\": []}"
    })
    void testInvalidRequest(String body) throws Exception {
        mvc_.perform(post("/polling/start")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(httpService_);
    }

    @Test
    void testInvalidCoordinates() throws Exception {
        String body = """
            {
              "apis": ["osrm"],
              "sources": {
                "osrm": [
                  {
                    "startLongitude": "30.3158",
                    "startLatitude": "999",
                    "endLongitude": "30.3609",
                    "endLatitude": "59.9311"
                  }
                ]
              }
            }
            """;

        mvc_.perform(post("/polling/start")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isBadRequest());

        mvc_.perform(get("/polling/status"))
                .andExpect(jsonPath("$.running").value(false));

        verifyNoInteractions(httpService_);
    }

    @Test
    void testStatus() throws Exception {
        mvc_.perform(get("/polling/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(false))
                .andExpect(jsonPath("$.apis").isEmpty());
    }

    @Test
    void testStopWithoutStart() throws Exception {
        mvc_.perform(post("/polling/stop"))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"csv", "json"})
    void testStartAndReadData(String format) throws Exception {
        String response = """
            {
              "pages": [
                {
                  "id": 123,
                  "title": "Эрмитаж",
                  "key": "Эрмитаж",
                  "description": "Музей в Санкт-Петербурге"
                }
              ]
            }
            """;

        when(httpService_.get(contains("wikipedia.org")))
                .thenReturn(response);

        Path file = tempDir_.resolve("test." + format);

        String body = """
            {
              "apis": ["wikipedia"],
              "n": 2,
              "t": 60,
              "format": "%s",
              "file": %s,
              "mode": "create",
              "sources": {
                "wikipedia": [
                  {"query": "Эрмитаж"}
                ]
              }
            }
            """.formatted(format, new Gson().toJson(file.toString()));

        mvc_.perform(post("/polling/start")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk());

        mvc_.perform(get("/polling/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.n").value(2))
                .andExpect(jsonPath("$.t").value(60));

        mvc_.perform(post("/polling/start")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isConflict());

        verify(httpService_, timeout(5000))
                .get(contains("wikipedia.org"));

        mvc_.perform(post("/polling/stop"))
                .andExpect(status().isOk());

        assertTrue(Files.exists(file));

        mvc_.perform(get("/data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("wikipedia"))
                .andExpect(jsonPath("$[0].title").value("Эрмитаж"));

        mvc_.perform(get("/data")
                        .param("source", "wikipedia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mvc_.perform(get("/data")
                        .param("source", "osrm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void testInvalidJson() throws Exception {
        mvc_.perform(post("/polling/start")
                        .contentType("application/json")
                        .content("{invalid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(httpService_);
    }
}