package aggregator.model;

import java.util.List;
import java.util.Map;

public record StartRequest(
        List< String > apis,
        Integer n,
        Integer t,
        String format,
        String file,
        String mode,
        Map< String, List< Map< String, String > > > sources
) {
    public StartRequest() {
        this(null, null, null, null, null, null, null);
    }
}