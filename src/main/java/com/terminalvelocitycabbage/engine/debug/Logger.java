package com.terminalvelocitycabbage.engine.debug;

import org.fusesource.jansi.AnsiConsole;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Date;

/**
 * Prints messages to the console and writes them to logs/latest.log as they come, so the file is complete however the program ends
 */
public class Logger {

    private static final int KEPT_LOGS = 10; //of earlier runs, besides the latest
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String namespace;
    private final Path folder;

    private boolean opened; //whether opening the file was tried, which the first message does: most loggers never get one (see Log)
    private PrintWriter file; //null if it can't be written

    private final Date date = new Date();

    private boolean showTimestamp = false;
    private boolean showAdditionalInfo = true;
    private boolean debugMode = false;
    private boolean showNamespace = false;

    public Logger(String namespace) {
        this(namespace, Path.of("logs"));
    }

    Logger(String namespace, Path folder) {
        this.namespace = namespace;
        this.folder = folder;
    }

    protected synchronized void log(LogLevel level, String message) {
        if (level == LogLevel.DEBUG && !debugMode) return;
        write(level, message); //before the console, whose native code could crash
        date.setTime(System.currentTimeMillis());
        new LogMessage(level, message, showNamespace).printToConsole(date, namespace, true, showTimestamp);
    }

    protected synchronized void log(LogLevel level, String message, String additionalInfo) {
        log(level, message);
        if (showAdditionalInfo || debugMode) log(level, additionalInfo);
    }

    protected synchronized void log(LogLevel level, String message, Throwable throwable) {
        var trace = new StringWriter();
        throwable.printStackTrace(new PrintWriter(trace));
        write(level, message + System.lineSeparator() + trace);
        date.setTime(System.currentTimeMillis());
        new LogMessage(level, message, showNamespace).errorToConsole(date, namespace, true, showTimestamp);
        AnsiConsole.err().print(trace);
    }

    protected synchronized void log(LogLevel level, String message, String additionalInfo, Throwable throwable) {
        log(level, message, throwable);
        if (showAdditionalInfo || debugMode) log(level, additionalInfo);
    }

    private void write(LogLevel level, String text) {
        if (!opened) {
            opened = true;
            try {
                file = open();
            } catch (IOException e) {
                System.err.println("Can't write a log file in " + folder.toAbsolutePath() + ": " + e);
            }
        }
        if (file != null) file.println(LocalTime.now().format(TIME) + " " + level.prefix + " " + text);
    }

    //Starts latest.log. The one before is renamed to when that was, which works even while another process is still writing it
    private PrintWriter open() throws IOException {
        Files.createDirectories(folder);
        Path latest = folder.resolve("latest.log");
        if (Files.exists(latest)) Files.move(latest, folder.resolve(System.currentTimeMillis() + ".log"));
        try (var files = Files.list(folder)) {
            files.filter(log -> log.getFileName().toString().matches("\\d+\\.log")).sorted(Comparator.reverseOrder())
                    .skip(KEPT_LOGS).toList().forEach(log -> log.toFile().delete());
        }
        return new PrintWriter(Files.newBufferedWriter(latest), true); //flushes every message
    }

    /**
     * Closes the log file. Anything logged after only goes to the console
     */
    protected synchronized void close() {
        opened = true;
        if (file != null) file.close();
    }

    public Logger timestamp(boolean showTimestamp) {
        this.showTimestamp = showTimestamp;
        return this;
    }

    public Logger additionalInfo(boolean showAdditionalInfo) {
        this.showAdditionalInfo = showAdditionalInfo;
        return this;
    }

    public Logger debugMode(boolean debugMode) {
        this.debugMode = debugMode;
        return this;
    }

    public Logger showNamespace(boolean showNamespace) {
        this.showNamespace = showNamespace;
        return this;
    }

    //What to know about the computer something crashed on
    protected void logSystemInfo() {
        Log.info(SystemInfo.getAvailableProcessors() + " logical processors");
        Log.info(Math.round(SystemInfo.getFreeMemory()/256.0/102.4) / 10d + "GB free of "
                + Math.round(SystemInfo.getMaxMemory()/256.0/102.4) /10d + "GB system memory. limit: "
                + SystemInfo.getAllocatedMemory() + "GB");
        Log.info(SystemInfo.getArchitecture());
        Log.info(SystemInfo.getOSName() + " version "
                + SystemInfo.getOSVersion());
        Log.info(SystemInfo.getGpuVendor() + " model "
                + SystemInfo.getGpuModel() + " version");
        Log.info(SystemInfo.getGpuVersion());
    }
}
