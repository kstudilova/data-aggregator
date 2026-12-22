package aggregator.source;

import aggregator.exception.InvalidQueryParamsException;
import aggregator.model.QueryParams;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import aggregator.exception.ApiResponseException;
import aggregator.model.AggregatedRecord;
import aggregator.parser.JsonResponseParser;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component("osrm")
public class OsrmSource implements DataSource {
    private static final String BASE_URL = "https://router.project-osrm.org/route/v1/driving/";

    private final JsonResponseParser jsonParser_;

    public OsrmSource(JsonResponseParser parser) {
        jsonParser_ = parser;
    }

    @Override
    public String getName() {
        return "osrm";
    }

    @Override
    public void validate(QueryParams params) {
        validateCoordinate(params, "startLongitude", 180);
        validateCoordinate(params, "startLatitude", 90);
        validateCoordinate(params, "endLongitude", 180);
        validateCoordinate(params, "endLatitude", 90);
    }

    @Override
    public String buildUrl(QueryParams params) {
        Map<String, String> coordinates = params.getParams();

        return BASE_URL
                + coordinates.get("startLongitude") + ","
                + coordinates.get("startLatitude") + ";"
                + coordinates.get("endLongitude") + ","
                + coordinates.get("endLatitude")
                + "?overview=false&alternatives=true";
    }

    @Override
    public List< AggregatedRecord > parse(JsonObject root, QueryParams params) {
        Map< String, String > coordinates = params.getParams();

        String startLongitude = coordinates.get("startLongitude");
        String startLatitude = coordinates.get("startLatitude");
        String endLongitude = coordinates.get("endLongitude");
        String endLatitude = coordinates.get("endLatitude");

        String code = jsonParser_.getRequiredString(root, "code");
        if (!code.equals("Ok")) {
            throw new ApiResponseException("OSRM не смог построить маршрут: " + code);
        }

        JsonArray routes = jsonParser_.getRequiredArray(root, "routes");
        if (routes.isEmpty()) {
            throw new ApiResponseException("OSRM не вернул ни одного маршрута");
        }

        JsonArray waypoints = jsonParser_.getRequiredArray(root, "waypoints");
        if (waypoints.size() != 2) {
            throw new ApiResponseException("Ожидались начальная и конечная точки маршрута");
        }

        JsonElement startElement = waypoints.get(0);
        JsonElement endElement = waypoints.get(1);

        if (!startElement.isJsonObject() || !endElement.isJsonObject()) {
            throw new ApiResponseException("В массиве waypoints ожидались объекты точек маршрута");
        }

        JsonObject startPoint = startElement.getAsJsonObject();
        JsonObject endPoint = endElement.getAsJsonObject();

        String startName = jsonParser_.getRequiredString(startPoint, "name");
        String endName = jsonParser_.getRequiredString(endPoint, "name");

        String startLabel = startName.isBlank() ? startLongitude + ", " + startLatitude : startName;
        String endLabel = endName.isBlank() ? endLongitude + ", " + endLatitude : endName;

        List< AggregatedRecord > records = new ArrayList< >();
        Instant fetchedAt = Instant.now();
        int routeNumber = 1;

        for (JsonElement routeElement : routes) {
            if (!routeElement.isJsonObject()) {
                throw new ApiResponseException("В массиве routes ожидался объект маршрута");
            }
            JsonObject route = routeElement.getAsJsonObject();

            double distance = jsonParser_.getRequiredDouble(route, "distance");
            double duration = jsonParser_.getRequiredDouble(route, "duration");

            Map< String, String > attributes = new HashMap< >();

            attributes.put("distanceMeters", Double.toString(distance));
            attributes.put("durationSeconds", Double.toString(duration));

            attributes.put("startLongitude", startLongitude);
            attributes.put("startLatitude", startLatitude);
            attributes.put("endLongitude", endLongitude);
            attributes.put("endLatitude", endLatitude);

            attributes.put("startName", startName);
            attributes.put("endName", endName);
            attributes.put("routeNumber", Integer.toString(routeNumber));

            String title = "Маршрут " + routeNumber + ": " + startLabel + " -> " + endLabel;

            AggregatedRecord record = new AggregatedRecord(getName(), "route", title, fetchedAt, attributes);
            records.add(record);
            routeNumber++;
        }
        return records;
    }

    private void validateCoordinate(QueryParams params, String name, int limit) {
        String value = params.getParams().get(name);

        if (value == null || value.isBlank()) {
            throw new InvalidQueryParamsException("Отсутствует координата: " + name);
        }

        if (!value.matches("-?\\d+(\\.\\d+)?")) {
            throw new InvalidQueryParamsException("Некорректный формат координаты: " + name);
        }

        double coordinate = Double.parseDouble(value);

        if (!Double.isFinite(coordinate) || Math.abs(coordinate) > limit) {
            throw new InvalidQueryParamsException("Недопустимая координата: " + name);
        }
    }
}
