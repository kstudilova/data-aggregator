package app;

import cli.CliParser;
import cli.ConsoleApplication;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import exception.ApiResponseException;
import exception.CliException;
import exception.RegistryException;
import http.HttpService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import parser.JsonResponseParser;
import service.DataAggregator;
import source.*;
import storage.CsvStorage;
import storage.JsonStorage;
import storage.StorageRegistry;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class Application {
    static void main(String[] args) {
        new Application().run(args);
    }

    private static final Logger logger = LoggerFactory.getLogger(Application.class);

    public void run(String[] args) {
        HttpService httpService = new HttpService();
        JsonResponseParser jsonParser = new JsonResponseParser();
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        ConsoleApplication application = getApplication(httpService, jsonParser, gson);

        try {
            application.run(args);
        } catch (CliException e) {
            logger.error("Ошибка аргументов", e);
        } catch (RegistryException e) {
            logger.error("Ошибка выбора", e);
        } catch (ApiResponseException e) {
            logger.error("Ошибка ответа API", e);
        } catch (JsonParseException e) {
            logger.error("Ошибка разбора JSON", e);
        } catch (IllegalArgumentException e) {
            logger.error("Некорректное значение", e);
        } catch (IOException e) {
            logger.error("Ошибка ввода-вывода", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Выполнение прервано", e);
        }
    }

    private static ConsoleApplication getApplication(HttpService httpService, JsonResponseParser jsonParser, Gson gson) {
        SourceRegistry sourceRegistry = new SourceRegistry(List.of(
                new OpenVanSource(httpService, "ru", jsonParser),
                new WikipediaSource(httpService,"Казанский собор", jsonParser),
                new OsrmSource(httpService, jsonParser, 30.3158, 59.9391, 30.3609, 59.9311)
        ));

        StorageRegistry storageRegistry = new StorageRegistry(Map.of("csv", new CsvStorage(gson), "json", new JsonStorage(gson)));

        DataAggregator aggregator = new DataAggregator();

        return new ConsoleApplication(new CliParser(), sourceRegistry, storageRegistry, aggregator);
    }
}