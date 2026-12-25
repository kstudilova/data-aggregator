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

@Component("wikipedia")
public class WikipediaSource implements DataSource {
    private static final String BASE_URL = "https://ru.wikipedia.org/w/rest.php/v1/search/page";

    private final JsonResponseParser jsonParser_;

    public WikipediaSource(JsonResponseParser parser) {
        jsonParser_ = parser;
    }

    @Override
    public String getName() {
        return "wikipedia";
    }

    @Override
    public void validate(QueryParams params) {
        String query = params.getParams().get("query");

        if (query == null || query.isBlank()) {
            throw new InvalidQueryParamsException("Wikipedia: необходимо указать поисковый запрос");
        }
    }

    @Override
    public String buildUrl(QueryParams params) {
        QueryParams apiParams = new QueryParams();

        apiParams.add("q", params.getParams().get("query"));
        apiParams.add("limit", "3");

        return BASE_URL + "?" + apiParams.toQueryString();
    }

    @Override
    public List< AggregatedRecord > parse(JsonObject root, QueryParams params) {
        JsonArray pages = jsonParser_.getRequiredArray(root, "pages");

        List< AggregatedRecord > records = new ArrayList< >();
        Instant fetchedAt = Instant.now();

        for (JsonElement element : pages) {
            if (!element.isJsonObject()) {
                throw new ApiResponseException("В массиве pages ожидался объект статьи");
            }
            JsonObject page = element.getAsJsonObject();

            String key = jsonParser_.getRequiredString(page, "key");

            Map< String, String > attributes = new HashMap< >();
            attributes.put("key", key);
            attributes.put("query", params.getParams().get("query"));

            JsonElement descriptionElement = page.get("description");
            if (descriptionElement != null && !descriptionElement.isJsonNull()) {
                String description = jsonParser_.getRequiredString(page, "description");
                attributes.put("description", description);
            }

            JsonElement idElement = page.get("id");
            if (idElement == null || !idElement.isJsonPrimitive() || !idElement.getAsJsonPrimitive().isNumber()) {
                throw new ApiResponseException("В ответе Wikipedia отсутствует или некорректно поле id");
            }
            attributes.put("id", idElement.getAsString());

            String title = jsonParser_.getRequiredString(page, "title");
            AggregatedRecord record = new AggregatedRecord(getName(), "place", title, fetchedAt, attributes);
            records.add(record);
        }
        return records;
    }

}
