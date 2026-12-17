package com.example.employeemanager.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DotEnvLoaderTest {

    @Test
    void parsesKeyValuesCommentsAndQuotes(@TempDir Path dir) throws IOException {
        Path file = dir.resolve(".env");
        Files.writeString(file, "# comment\nDB_HOST=localhost\n\nDB_PASSWORD=\"s3cret value\"\nBAD LINE\nDB_PORT = 5433\n");
        Map<String, String> values = DotEnvLoader.load(file);
        assertEquals("localhost", values.get("DB_HOST"));
        assertEquals("s3cret value", values.get("DB_PASSWORD"));
        assertEquals("5433", values.get("DB_PORT"));
        assertFalse(values.containsKey("BAD LINE"));
    }

    @Test
    void missingFileGivesEmptyMap(@TempDir Path dir) {
        assertTrue(DotEnvLoader.load(dir.resolve("nope.env")).isEmpty());
    }
}
