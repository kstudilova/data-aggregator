package aggregator.exception;

public class PollingAlreadyRunningException extends RuntimeException {
    public PollingAlreadyRunningException(String message) {
        super(message);
    }
}