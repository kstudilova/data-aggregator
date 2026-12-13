package aggregator.config;

import aggregator.model.QueryParams;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AppConfigTest {

    @Autowired
    private AppProperties appProperties;

    @Autowired
    @Qualifier("defaultParams")
    private Map<String, List<QueryParams>> defaultParams;

    @Test
    void testDefaultSettings() {
        assertEquals(3, appProperties.getDefaultN());
        assertEquals(10, appProperties.getDefaultT());
        assertEquals("json", appProperties.getDefaultFormat());
        assertEquals("append", appProperties.getDefaultMode());
        assertEquals("data.json", appProperties.getDefaultFilePath());
    }

    @Test
    void testDefaultParams() {
        assertEquals(3, defaultParams.size());

        assertEquals(2, defaultParams.get("openvan").size());
        assertEquals(2, defaultParams.get("wikipedia").size());
        assertEquals(2, defaultParams.get("osrm").size());

        assertEquals("ru", defaultParams.get("openvan")
                .getFirst().getParams().get("country"));

        assertEquals("Казанский собор", defaultParams.get("wikipedia")
                .getFirst().getParams().get("query"));
    }
}