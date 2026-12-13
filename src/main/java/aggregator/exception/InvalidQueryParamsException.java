package aggregator.exception;

public class InvalidQueryParamsException extends RuntimeException {
    public InvalidQueryParamsException(String message) {
        super(message);
    }
}