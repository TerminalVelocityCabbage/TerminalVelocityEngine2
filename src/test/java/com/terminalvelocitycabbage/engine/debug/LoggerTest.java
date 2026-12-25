package com.terminalvelocitycabbage.engine.debug;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LoggerTest {

    @TempDir
    Path folder;

    private String read(String name) throws IOException {
        return Files.readString(folder.resolve(name));
    }

    @Test
    void messagesAreInTheFileBeforeItIsClosed() throws IOException {
        var logger = new Logger("test", folder);
        assertFalse(Files.exists(folder.resolve("latest.log"))); //only a logger that is used has one
        logger.log(LogLevel.INFO, "first");
        assertTrue(read("latest.log").endsWith("[INFO] first" + System.lineSeparator()));
        logger.log(LogLevel.DEBUG, "hidden");
        logger.log(LogLevel.CRASH, "broke", new RuntimeException("outer", new IOException("inner")));
        assertFalse(read("latest.log").contains("hidden"));
        assertTrue(read("latest.log").contains("Caused by: java.io.IOException: inner"));
        logger.close();
        logger.log(LogLevel.INFO, "late"); //only goes to the console
        assertFalse(read("latest.log").contains("late"));
    }

    @Test
    void earlierLogsAreKeptUpToALimit() throws IOException {
        for (int i = 10; i < 22; i++) Files.writeString(folder.resolve("10000000000" + i + ".log"), ""); //named by milliseconds, long ago
        Files.writeString(folder.resolve("notes.log"), "");
        var running = new Logger("running", folder);
        running.log(LogLevel.INFO, "from the first");
        var logger = new Logger("test", folder); //while the other still writes its file
        logger.log(LogLevel.INFO, "from the second");
        running.log(LogLevel.INFO, "still the first");

        assertFalse(read("latest.log").contains("first"));
        try (var files = Files.list(folder)) {
            var kept = files.map(file -> file.getFileName().toString()).filter(name -> name.matches("\\d+\\.log")).sorted().toList();
            assertEquals(10, kept.size());
            assertEquals("1000000000013.log", kept.getFirst());
            assertTrue(read(kept.getLast()).contains("still the first"));
        }
        assertTrue(Files.exists(folder.resolve("notes.log")));
        running.close();
        logger.close();
    }
}
