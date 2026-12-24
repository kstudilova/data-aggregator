package aggregator.exception;

public class PollingStopException extends RuntimeException {
    public PollingStopException(String message) {
        super(message);
    }

    public PollingStopException(String message, Throwable cause) {
        super(message, cause);
    }
}