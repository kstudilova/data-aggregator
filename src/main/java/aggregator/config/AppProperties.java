package aggregator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private int defaultN;
    private int defaultT;
    private String defaultFilePath;
    private String defaultFormat;
    private String defaultMode;
    private List< String > defaultApis;
    private Map< String, List< Map< String, String > > > sources;

    public int getDefaultN() {
        return defaultN;
    }

    public void setDefaultN(int defaultN) {
        this.defaultN = defaultN;
    }

    public int getDefaultT() {
        return defaultT;
    }

    public void setDefaultT(int defaultT) {
        this.defaultT = defaultT;
    }

    public String getDefaultFilePath() {
        return defaultFilePath;
    }

    public void setDefaultFilePath(String defaultFilePath) {
        this.defaultFilePath = defaultFilePath;
    }

    public String getDefaultFormat() {
        return defaultFormat;
    }

    public void setDefaultFormat(String defaultFormat) {
        this.defaultFormat = defaultFormat;
    }

    public String getDefaultMode() {
        return defaultMode;
    }

    public void setDefaultMode(String defaultMode) {
        this.defaultMode = defaultMode;
    }

    public List<String> getDefaultApis() {
        return defaultApis;
    }

    public void setDefaultApis(List<String> defaultApis) {
        this.defaultApis = defaultApis;
    }

    public Map<String, List<Map<String, String>>> getSources() {
        return sources;
    }

    public void setSources(Map<String, List<Map<String, String>>> sources) {
        this.sources = sources;
    }
}