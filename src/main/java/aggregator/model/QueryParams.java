package aggregator.model;

import aggregator.exception.InvalidQueryParamsException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;

public class QueryParams {
    private final Map< String, String > params_ = new HashMap<>();

    public Map< String, String > getParams() {
        return Map.copyOf(params_);
    }

    public void add(String key, String value) {
        if (key == null || value == null) {
            throw new InvalidQueryParamsException("Название и значение параметра не должны быть null");
        }

        params_.put(key, value);
    }

    public String toQueryString() {
        StringJoiner joiner = new StringJoiner("&");

        for (Map.Entry< String, String > entry : params_.entrySet()) {
            String key = encode(entry.getKey());
            String value = encode(entry.getValue());

            joiner.add(key + "=" + value);
        }

        return joiner.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}