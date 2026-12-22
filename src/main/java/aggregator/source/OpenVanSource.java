package aggregator.source;

import aggregator.exception.InvalidQueryParamsException;
import aggregator.model.QueryParams;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import aggregator.exception.ApiResponseException;
import aggregator.http.HttpService;
import aggregator.model.AggregatedRecord;
import aggregator.parser.JsonResponseParser;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.*;

@Component("openvan")
public class OpenVanSource implements DataSource {
    private static final String BASE_URL = "https://openvan.camp/api/fuel/prices";

    private final JsonResponseParser jsonParser_;

    public OpenVanSource(JsonResponseParser parser) {
        jsonParser_ = parser;
    }

    @Override
    public String getName() {
        return "openvan";
    }

    @Override
    public void validate(QueryParams params) {
        String country = params.getParams().get("country");

        if (country == null || country.isBlank()) {
            throw new InvalidQueryParamsException(
                    "OpenVan: необходимо указать страну"
            );
        }

        if (!country.matches("[a-zA-Z]{2}")) {
            throw new InvalidQueryParamsException(
                    "Код страны должен состоять из двух латинских букв"
            );
        }
    }

    @Override
    public String buildUrl(QueryParams params) {
        return BASE_URL + "?" + params.toQueryString();
    }

    @Override
    public List< AggregatedRecord > parse(JsonObject root, QueryParams params) {
        JsonElement success = root.get("success");

        if (success == null || !success.isJsonPrimitive() || !success.getAsJsonPrimitive().isBoolean()) {
            throw new ApiResponseException("В ответе OpenVan отсутствует или некорректно поле success");
        }

        if (!success.getAsBoolean()) {
            throw new ApiResponseException("OpenVan сообщил об ошибке");
        }

        JsonObject data = jsonParser_.getRequiredObject(root, "data");

        String countryCode = params.getParams().get("country").toUpperCase(Locale.ROOT);
        JsonObject countryData = jsonParser_.getRequiredObject(data, countryCode);

        JsonObject prices = jsonParser_.getRequiredObject(countryData, "prices");
        JsonObject currencies = jsonParser_.getRequiredObject(countryData, "currencies");
        JsonObject units = jsonParser_.getRequiredObject(countryData, "units");

        List< AggregatedRecord > records = new ArrayList< >();
        Instant fetchedAt = Instant.now();

        for (Map.Entry< String, JsonElement > entry : prices.entrySet()) {
            String fuelType = entry.getKey();
            JsonElement priceElement = entry.getValue();

            if (priceElement.isJsonNull()) {
                continue;
            }

            if (!priceElement.isJsonPrimitive() || !priceElement.getAsJsonPrimitive().isNumber()) {
                throw new ApiResponseException("Некорректная цена для: " + fuelType);
            }
            String price = priceElement.getAsString();

            JsonElement currencyElement = currencies.get(fuelType);
            JsonElement unitElement = units.get(fuelType);
            if (currencyElement == null || currencyElement.isJsonNull() || unitElement == null || unitElement.isJsonNull()) {
                throw new ApiResponseException("Не указаны валюта или единица измерения для: " + fuelType);
            }
            if (!currencyElement.isJsonPrimitive() || !currencyElement.getAsJsonPrimitive().isString() || !unitElement.isJsonPrimitive() || !unitElement.getAsJsonPrimitive().isString()) {
                throw new ApiResponseException("Некорректная валюта или единица измерения для: " + fuelType);
            }

            String currency = currencyElement.getAsString();
            String unit = unitElement.getAsString();

            Map< String, String > attributes = new HashMap< >();
            attributes.put("country", countryCode);
            attributes.put("fuelType", fuelType);
            attributes.put("price", price);
            attributes.put("currency", currency);
            attributes.put("unit", unit);

            AggregatedRecord record = new AggregatedRecord(getName(), "fuel", fuelType + " - " + countryCode, fetchedAt, attributes);

            records.add(record);
        }

        if (records.isEmpty()) {
            throw new ApiResponseException("Нет доступных цен на топливо для страны " + countryCode);
        }
        return records;
    }
}
