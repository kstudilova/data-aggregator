package aggregator.exception;

public class PollingInterruptedException extends RuntimeException {
    public PollingInterruptedException(String message, Throwable cause) {
        super(message, cause);
    }

    public PollingInterruptedException(String message) {
        super(message);
    }
}