package aggregator.config;

import aggregator.model.QueryParams;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        int defaultN,
        int defaultT,
        String defaultFilePath,
        String defaultFormat,
        String defaultMode,
        List<String> defaultApis,
        Map<String, List<Map<String, String>>> sources
) {
    public Map<String, List<QueryParams>> convertSourcesToQueryParams() {
        Map<String, List<QueryParams>> result = new HashMap<>();

        if (sources == null) {
            return result;
        }

        for (Map.Entry<String, List<Map<String, String>>> entry : sources.entrySet()) {
            List<QueryParams> queries = new ArrayList<>();

            for (Map<String, String> parameters : entry.getValue()) {
                QueryParams query = new QueryParams();

                parameters.forEach(query::add);

                queries.add(query);
            }

            result.put(entry.getKey(), queries);
        }

        return result;
    }
}