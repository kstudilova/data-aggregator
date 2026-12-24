package aggregator.controller;

import aggregator.exception.InvalidPollingParamsException;
import aggregator.exception.InvalidQueryParamsException;
import aggregator.exception.PollingAlreadyRunningException;
import aggregator.exception.PollingStopException;
import aggregator.exception.RegistryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({
            InvalidPollingParamsException.class,
            InvalidQueryParamsException.class,
            RegistryException.class
    })
    public ResponseEntity< String > handleBadRequest(RuntimeException e) {
        logger.error("Ошибка параметров запроса", e);

        return ResponseEntity.badRequest().body(e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleInvalidJson(HttpMessageNotReadableException e) {
        logger.error("Ошибка чтения JSON-запроса", e);

        return ResponseEntity.badRequest().body("Некорректное тело запроса");
    }

    @ExceptionHandler(PollingAlreadyRunningException.class)
    public ResponseEntity<String> handleConflict(PollingAlreadyRunningException e) {
        logger.error("Повторный запуск опроса", e);

        return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity< String > handleIOException(IOException e) {
        logger.error("Ошибка ввода-вывода", e);

        return ResponseEntity.internalServerError().body("Ошибка работы с файлом");
    }

    @ExceptionHandler(PollingStopException.class)
    public ResponseEntity< String > handleStopError(PollingStopException e) {
        logger.error("Ошибка остановки планировщика", e);

        return ResponseEntity.internalServerError().body("Не удалось завершить остановку опроса");
    }
}