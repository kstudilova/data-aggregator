package aggregator.exception;

public class InvalidQueryParamsException extends RuntimeException {
    public InvalidQueryParamsException(String message) {
        super(message);
    }

    public InvalidQueryParamsException(String message, Throwable cause) {
        super(message, cause);
    }
}