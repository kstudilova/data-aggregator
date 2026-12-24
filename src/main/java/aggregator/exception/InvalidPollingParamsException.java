package aggregator.exception;

public class InvalidPollingParamsException extends RuntimeException {
    public InvalidPollingParamsException(String message) {
        super(message);
    }
}