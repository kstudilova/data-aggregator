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

class OpenVanSourceTest {
    private OpenVanSource source_;
    private QueryParams params_;

    @BeforeEach
    void setUp() {
        source_ = new OpenVanSource(new JsonResponseParser());
        params_ = new QueryParams();
    }

    @Test
    void testValidCountry() {
        params_.add("country", "ru");

        assertDoesNotThrow(() -> source_.validate(params_));
    }

    @Test
    void testMissingCountry() {
        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {"r", "rus", "12", "ру", "r1", "", "   "})
    void testInvalidCountry(String country) {
        params_.add("country", country);

        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(params_));
    }

    @Test
    void testBuildUrl() {
        params_.add("country", "ru");

        String url = source_.buildUrl(params_);

        assertEquals("https://openvan.camp/api/fuel/prices?country=ru", url);
    }

    @Test
    void testParse() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true,
              "data": {
                "RU": {
                  "prices": {
                    "gasoline": 75.5,
                    "diesel": 82.3
                  },
                  "currencies": {
                    "gasoline": "RUB",
                    "diesel": "RUB"
                  },
                  "units": {
                    "gasoline": "liter",
                    "diesel": "liter"
                  }
                }
              }
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertEquals(2, records.size());

        AggregatedRecord record = records.getFirst();

        assertEquals("openvan", record.getSource());
        assertEquals("fuel", record.getCategory());
        assertEquals("gasoline - RU", record.getTitle());
        assertNotNull(record.getFetchedAt());

        assertEquals("RU", record.getAttributes().get("country"));
        assertEquals("gasoline", record.getAttributes().get("fuelType"));
        assertEquals("75.5", record.getAttributes().get("price"));
        assertEquals("RUB", record.getAttributes().get("currency"));
        assertEquals("liter", record.getAttributes().get("unit"));
    }

    @Test
    void testUnsuccessfulResponse() {
        params_.add("country", "ru");

        String json = """
            {
              "success": false
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"success\": null}",
            "{\"success\": 123}",
            "{\"success\": \"true\"}"
    })
    void testInvalidSuccess(String json) {
        params_.add("country", "ru");

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testMissingData() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testSkipNullPrice() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true,
              "data": {
                "RU": {
                  "prices": {
                    "gasoline": null,
                    "diesel": 82.3
                  },
                  "currencies": {
                    "diesel": "RUB"
                  },
                  "units": {
                    "diesel": "liter"
                  }
                }
              }
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List<AggregatedRecord> records = source_.parse(root, params_);

        assertEquals(1, records.size());
        assertEquals("diesel", records.getFirst().getAttributes().get("fuelType"));
    }

    @Test
    void testInvalidPrice() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true,
              "data": {
                "RU": {
                  "prices": {"gasoline": "abc"},
                  "currencies": {"gasoline": "RUB"},
                  "units": {"gasoline": "liter"}
                }
              }
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testMissingCurrency() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true,
              "data": {
                "RU": {
                  "prices": {"gasoline": 75.5},
                  "currencies": {},
                  "units": {"gasoline": "liter"}
                }
              }
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testNoAvailablePrices() {
        params_.add("country", "ru");

        String json = """
            {
              "success": true,
              "data": {
                "RU": {
                  "prices": {"gasoline": null},
                  "currencies": {},
                  "units": {}
                }
              }
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }
}