package aggregator.config;

import aggregator.http.HttpService;
import aggregator.model.QueryParams;
import aggregator.parser.JsonResponseParser;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;

@Configuration
@EnableConfigurationProperties(AppProperties.class)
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

    @Bean
    public Map< String, List< QueryParams > > defaultParams(AppProperties appProperties) {
        return appProperties.convertSourcesToQueryParams();
    }

    @Bean
    @Scope("prototype")
    public ScheduledThreadPoolExecutor pollingPool() {
        return new ScheduledThreadPoolExecutor(1);
    }
}