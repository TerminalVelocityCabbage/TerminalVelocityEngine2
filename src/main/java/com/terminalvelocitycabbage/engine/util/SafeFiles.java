package com.terminalvelocitycabbage.engine.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class SafeFiles {

    private SafeFiles() {
    }

    // Replaces a text file, making the folders it is in, by writing a temporary one then moving it over, so a crash never leaves half of one
    public static void write(Path file, String text) throws IOException {
        var target = file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        var written = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(written, text);
        Files.move(written, target, REPLACE_EXISTING, ATOMIC_MOVE);
    }
}
