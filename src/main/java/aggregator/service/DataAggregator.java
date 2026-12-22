package aggregator.service;

import aggregator.http.HttpService;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.parser.JsonResponseParser;
import aggregator.source.DataSource;
import aggregator.source.SourceRegistry;
import com.google.gson.JsonObject;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class DataAggregator {
    private final SourceRegistry sourceRegistry_;
    private final HttpService httpService_;
    private final JsonResponseParser jsonParser_;

    public DataAggregator(SourceRegistry sourceRegistry, HttpService httpService, JsonResponseParser jsonParser) {
        sourceRegistry_ = sourceRegistry;
        httpService_ = httpService;
        jsonParser_ = jsonParser;
    }

    public List< AggregatedRecord > collect(String sourceName, QueryParams params) throws IOException, InterruptedException {
        DataSource source = sourceRegistry_.select(sourceName);

        source.validate(params);

        String url = source.buildUrl(params);

        String responseBody = httpService_.get(url);

        JsonObject root = jsonParser_.parse(responseBody);

        return source.parse(root, params);
    }
}
