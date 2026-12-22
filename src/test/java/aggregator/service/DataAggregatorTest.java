package aggregator.service;

import aggregator.exception.InvalidQueryParamsException;
import aggregator.exception.RegistryException;
import aggregator.http.HttpService;
import aggregator.model.AggregatedRecord;
import aggregator.model.QueryParams;
import aggregator.parser.JsonResponseParser;
import aggregator.source.SourceRegistry;
import aggregator.source.WikipediaSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataAggregatorTest {
    @Mock
    private HttpService httpService_;

    private DataAggregator aggregator_;
    private QueryParams params_;

    @BeforeEach
    void setUp() {
        JsonResponseParser parser = new JsonResponseParser();

        WikipediaSource wikipedia = new WikipediaSource(parser);

        SourceRegistry registry = new SourceRegistry(
                Map.of("wikipedia", wikipedia)
        );

        aggregator_ = new DataAggregator(registry, httpService_, parser);

        params_ = new QueryParams();
        params_.add("query", "Эрмитаж");
    }

    @Test
    void testCollect() throws IOException, InterruptedException {
        String json = """
            {
              "pages": [
                {
                  "id": 123,
                  "title": "Эрмитаж",
                  "key": "Эрмитаж",
                  "description": "Музей в Санкт-Петербурге"
                }
              ]
            }
            """;

        when(httpService_.get(anyString())).thenReturn(json);

        List< AggregatedRecord > records = aggregator_.collect("wikipedia", params_);

        assertEquals(1, records.size());

        AggregatedRecord record = records.getFirst();

        assertEquals("wikipedia", record.getSource());
        assertEquals("Эрмитаж", record.getTitle());
        assertEquals("place", record.getCategory());
        assertEquals("123", record.getAttributes().get("id"));

        verify(httpService_, times(1)).get(anyString());
    }

    @Test
    void testHttpError() throws IOException, InterruptedException {
        when(httpService_.get(anyString())).thenThrow(new IOException("Ошибка HTTP-запроса"));

        assertThrows(IOException.class, () -> aggregator_.collect("wikipedia", params_));

        verify(httpService_, times(1)).get(anyString());
    }

    @Test
    void testInterruptedException() throws IOException, InterruptedException {
        when(httpService_.get(anyString())).thenThrow(new InterruptedException("Запрос прерван"));

        assertThrows(InterruptedException.class, () -> aggregator_.collect("wikipedia", params_));

        verify(httpService_, times(1)).get(anyString());
    }

    @Test
    void testInvalidParams() {
        QueryParams invalidParams = new QueryParams();

        assertThrows(InvalidQueryParamsException.class, () -> aggregator_.collect("wikipedia", invalidParams));

        verifyNoInteractions(httpService_);
    }

    @Test
    void testUnknownSource() {
        assertThrows(RegistryException.class, () -> aggregator_.collect("unknown", params_));

        verifyNoInteractions(httpService_);
    }
}