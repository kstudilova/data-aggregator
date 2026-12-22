package aggregator.source;

import aggregator.exception.ApiResponseException;
import aggregator.exception.InvalidQueryParamsException;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.parser.JsonResponseParser;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WikipediaSourceTest {
    private WikipediaSource source_;
    private QueryParams params_;

    @BeforeEach
    void setUp() {
        source_ = new WikipediaSource(new JsonResponseParser());
        params_ = new QueryParams();
    }

    @Test
    void testValidQuery() {
        params_.add("query", "Казанский собор");

        assertDoesNotThrow(() -> source_.validate(params_));
    }

    @Test
    void testMissingQuery() {
        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t", "\n"})
    void testInvalidQuery(String query) {
        params_.add("query", query);

        assertThrows(InvalidQueryParamsException.class,
                () -> source_.validate(params_));
    }

    @Test
    void testBuildUrl() {
        params_.add("query", "Saint Petersburg");

        String url = source_.buildUrl(params_);

        assertTrue(url.startsWith("https://ru.wikipedia.org/w/rest.php/v1/search/page?"));

        assertTrue(url.contains("q=Saint+Petersburg"));
        assertTrue(url.contains("limit=3"));
    }

    @Test
    void testParse() {
        params_.add("query", "Казанский собор");

        String json = """
            {
              "pages": [
                {
                  "id": 62834,
                  "title": "Казанский собор (Санкт-Петербург)",
                  "key": "Казанский_собор_(Санкт-Петербург)",
                  "description": "Храм в Санкт-Петербурге"
                },
                {
                  "id": 304699,
                  "title": "Казанский собор (Москва)",
                  "key": "Казанский_собор_(Москва)",
                  "description": "Храм в Москве"
                }
              ]
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertEquals(2, records.size());

        AggregatedRecord record = records.getFirst();

        assertEquals("wikipedia", record.getSource());
        assertEquals("place", record.getCategory());
        assertEquals("Казанский собор (Санкт-Петербург)", record.getTitle());
        assertNotNull(record.getFetchedAt());

        assertEquals("62834", record.getAttributes().get("id"));
        assertEquals("Казанский_собор_(Санкт-Петербург)", record.getAttributes().get("key"));
        assertEquals("Храм в Санкт-Петербурге", record.getAttributes().get("description"));
        assertEquals("Казанский собор", record.getAttributes().get("query"));
    }

    @Test
    void testMissingDescription() {
        params_.add("query", "Эрмитаж");

        String json = """
            {
              "pages": [
                {
                  "id": 123,
                  "title": "Эрмитаж",
                  "key": "Эрмитаж"
                }
              ]
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertEquals(1, records.size());
        assertFalse(records.getFirst().getAttributes().containsKey("description"));
    }

    @Test
    void testEmptyPages() {
        params_.add("query", "Несуществующая статья");

        String json = """
            {
              "pages": []
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertTrue(records.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"pages\": null}",
            "{\"pages\": 123}",
            "{\"pages\": [123]}",
            "{\"pages\": [{}]}"
    })
    void testInvalidResponse(String json) {
        params_.add("query", "Эрмитаж");

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"abc\"", "true", "{}", "[]"})
    void testInvalidId(String id) {
        params_.add("query", "Эрмитаж");

        String json = """
            {
              "pages": [
                {
                  "id": %s,
                  "title": "Эрмитаж",
                  "key": "Эрмитаж"
                }
              ]
            }
            """.formatted(id);

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testMissingId() {
        params_.add("query", "Эрмитаж");

        String json = """
            {
              "pages": [
                {
                  "title": "Эрмитаж",
                  "key": "Эрмитаж"
                }
              ]
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }
}