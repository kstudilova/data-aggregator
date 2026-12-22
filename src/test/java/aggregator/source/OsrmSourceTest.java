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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OsrmSourceTest {
    private OsrmSource source_;
    private QueryParams params_;

    @BeforeEach
    void setUp() {
        source_ = new OsrmSource(new JsonResponseParser());

        params_ = new QueryParams();
        params_.add("startLongitude", "30.3158");
        params_.add("startLatitude", "59.9391");
        params_.add("endLongitude", "30.3609");
        params_.add("endLatitude", "59.9311");
    }

    @Test
    void testValidCoordinates() {
        assertDoesNotThrow(() -> source_.validate(params_));
    }

    @ParameterizedTest
    @CsvSource({
            "startLongitude, 181",
            "startLongitude, -181",
            "startLatitude, 91",
            "startLatitude, -91",
            "endLongitude, 180.1",
            "endLongitude, -180.1",
            "endLatitude, 90.1",
            "endLatitude, -90.1"
    })
    void testInvalidCoordinates(String name, String value) {
        params_.add(name, value);

        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(params_));
    }

    @ParameterizedTest
    @CsvSource({
            "startLongitude, 180",
            "startLongitude, -180",
            "startLatitude, 90",
            "startLatitude, -90",
            "endLongitude, 0",
            "endLatitude, 0"
    })
    void testBoundaryCoordinates(String name, String value) {
        params_.add(name, value);

        assertDoesNotThrow(() -> source_.validate(params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "   ", "abc", "12,5", "NaN",
            "Infinity", "12.3.4", "15f"
    })
    void testInvalidCoordinateFormat(String value) {
        params_.add("startLatitude", value);

        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(params_));
    }

    @Test
    void testMissingCoordinate() {
        QueryParams incompleteParams = new QueryParams();

        incompleteParams.add("startLongitude", "30.3158");
        incompleteParams.add("startLatitude", "59.9391");
        incompleteParams.add("endLongitude", "30.3609");

        assertThrows(InvalidQueryParamsException.class, () -> source_.validate(incompleteParams));
    }

    @Test
    void testBuildUrl() {
        String url = source_.buildUrl(params_);

        assertEquals(
                "https://router.project-osrm.org/route/v1/driving/"
                        + "30.3158,59.9391;30.3609,59.9311"
                        + "?overview=false&alternatives=true", url
        );
    }

    @Test
    void testParse() {
        String json = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 3824.3,
                  "duration": 374.3
                },
                {
                  "distance": 4200.5,
                  "duration": 410.2
                }
              ],
              "waypoints": [
                {"name": "Дворцовая площадь"},
                {"name": "Лиговский проспект"}
              ]
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertEquals(2, records.size());

        AggregatedRecord first = records.getFirst();
        AggregatedRecord second = records.get(1);

        assertEquals("osrm", first.getSource());
        assertEquals("route", first.getCategory());
        assertNotNull(first.getFetchedAt());

        assertEquals("Маршрут 1: Дворцовая площадь -> Лиговский проспект", first.getTitle());

        assertEquals("3824.3", first.getAttributes().get("distanceMeters"));
        assertEquals("374.3", first.getAttributes().get("durationSeconds"));
        assertEquals("1", first.getAttributes().get("routeNumber"));

        assertEquals("30.3158", first.getAttributes().get("startLongitude"));
        assertEquals("59.9391", first.getAttributes().get("startLatitude"));
        assertEquals("30.3609", first.getAttributes().get("endLongitude"));
        assertEquals("59.9311", first.getAttributes().get("endLatitude"));

        assertEquals("2", second.getAttributes().get("routeNumber"));
        assertEquals("4200.5", second.getAttributes().get("distanceMeters"));
        assertEquals("410.2", second.getAttributes().get("durationSeconds"));
    }

    @Test
    void testEmptyWaypointNames() {
        String json = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 1000.0,
                  "duration": 120.0
                }
              ],
              "waypoints": [
                {"name": ""},
                {"name": ""}
              ]
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List< AggregatedRecord > records = source_.parse(root, params_);

        assertEquals(1, records.size());

        assertEquals("Маршрут 1: 30.3158, 59.9391 -> 30.3609, 59.9311", records.getFirst().getTitle());
    }

    @Test
    void testInvalidResponseCode() {
        String json = """
            {
              "code": "NoRoute"
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @Test
    void testEmptyRoutes() {
        String json = """
            {
              "code": "Ok",
              "routes": []
            }
            """;

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "[]",
            "[{}]",
            "[{}, {}, {}]",
            "[123, 456]",
            "[null, null]"
    })
    void testInvalidWaypoints(String waypoints) {
        String json = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 1000.0,
                  "duration": 120.0
                }
              ],
              "waypoints": %s
            }
            """.formatted(waypoints);

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "123",
            "null",
            "{}",
            "{\"distance\": 1000}",
            "{\"duration\": 120}",
            "{\"distance\": \"abc\", \"duration\": 120}",
            "{\"distance\": 1000, \"duration\": null}"
    })
    void testInvalidRoute(String route) {
        String json = """
            {
              "code": "Ok",
              "routes": [%s],
              "waypoints": [
                {"name": "Дворцовая площадь"},
                {"name": "Лиговский проспект"}
              ]
            }
            """.formatted(route);

        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertThrows(ApiResponseException.class, () -> source_.parse(root, params_));
    }
}