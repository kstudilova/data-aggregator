package aggregator.config;

import aggregator.http.HttpService;
import aggregator.parser.JsonResponseParser;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    @Bean
    public HttpService httpService() {
        return new HttpService();
    }

    @Bean
    public JsonResponseParser jsonResponseParser() {
        return new JsonResponseParser();
    }

    @Bean
    public Gson gson() {
        return new GsonBuilder()
                .setPrettyPrinting()
                .create();
    }
}