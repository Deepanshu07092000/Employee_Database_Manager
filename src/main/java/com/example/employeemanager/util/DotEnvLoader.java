package com.example.employeemanager.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal reader for {@code .env} files ({@code KEY=value} per line, {@code #} comments).
 *
 * <p>It lets developers run the application from IntelliJ or {@code mvn exec:java} without exporting
 * environment variables by hand. Real environment variables always take precedence over the file.
 */
public final class DotEnvLoader {

    private DotEnvLoader() {
    }

    /**
     * @param file path of the .env file
     * @return the key/value pairs, or an empty map when the file does not exist or cannot be read
     */
    public static Map<String, String> load(Path file) {
        Map<String, String> values = new HashMap<>();
        if (!Files.isRegularFile(file)) {
            return values;
        }
        try {
            List<String> lines = Files.readAllLines(file);
            for (String raw : lines) {
                String line = raw.trim();
                int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq <= 0) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                values.put(key, stripQuotes(value));
            }
        } catch (IOException e) {
            // A missing or unreadable .env is not fatal: real environment variables may supply everything.
            return new HashMap<>();
        }
        return values;
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
