package aggregator.source;

import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import com.google.gson.JsonObject;

import java.util.List;

public interface DataSource {
    String getName();

    void validate(QueryParams params);

    String buildUrl(QueryParams params);

    List< AggregatedRecord > parse(JsonObject root, QueryParams params);
}
