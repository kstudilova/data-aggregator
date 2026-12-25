package aggregator.source;

import aggregator.exception.RegistryException;
import org.springframework.stereotype.Component;
import java.util.Map;

@Component
public class SourceRegistry {
    private final Map< String, DataSource > sources_;

    public SourceRegistry(Map< String, DataSource > sources) {
        for (Map.Entry< String, DataSource > entry : sources.entrySet()) {
            String name = entry.getKey();
            DataSource source = entry.getValue();

            if (!name.equals(source.getName())) {
                throw new RegistryException("Имя бина не совпадает с названием источника: " + name);
            }
        }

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