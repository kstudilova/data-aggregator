package aggregator.source;

import aggregator.exception.RegistryException;
import org.springframework.stereotype.Component;
import java.util.Map;

@Component
public class SourceRegistry {
    private final Map< String, DataSource > sources_;

    public SourceRegistry(Map< String, DataSource > sources) {
        sources_ = Map.copyOf(sources);
    }

    public DataSource select(String name) {
        DataSource source = sources_.get(name);

        if (source == null) {
            throw new RegistryException("Неизвестный источник: " + name);
        }

        return source;
    }
}