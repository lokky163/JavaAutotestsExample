package core.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public final class AppConfig {
    private static final String CONFIG_RESOURCE = "configs/application.properties";
    private static final AppConfig INSTANCE = new AppConfig();

    private final Properties properties;

    private AppConfig() {
        this.properties = loadProperties();
    }

    public static AppConfig get() {
        return INSTANCE;
    }

    public String get(String key) {
        return get(key, "");
    }

    public String get(String key, String defaultValue) {
        String value = System.getProperty(key);
        if (value == null) {
            value = properties.getProperty(key);
        }
        return value == null ? defaultValue : value;
    }

    public boolean flag(String key) {
        return Boolean.parseBoolean(get(key, "false"));
    }

    private static Properties loadProperties() {
        var result = new Properties();
        try (InputStream stream = AppConfig.class
                .getClassLoader()
                .getResourceAsStream(CONFIG_RESOURCE)) {
            if (stream != null) {
                result.load(stream);
            }
        } catch (IOException ignored) {
            result.clear();
        }
        return result;
    }
}
