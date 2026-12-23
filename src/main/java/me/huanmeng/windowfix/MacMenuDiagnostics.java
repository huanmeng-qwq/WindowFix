package me.huanmeng.windowfix;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Optional Cocoa diagnostics, isolated from the platform-independent mod entry point. */
final class MacMenuDiagnostics {
    private static boolean available;
    private static volatile String state = "Cocoa diagnostics unavailable";

    private MacMenuDiagnostics() {
    }

    static void install() {
        try {
            String override = System.getProperty("windowfix.mac.nativeLibrary");
            if (override != null && !override.isBlank()) {
                System.load(Path.of(override).toAbsolutePath().toString());
            } else {
                String arch = System.getProperty("os.arch", "");
                arch = arch.equals("aarch64") || arch.equals("arm64") ? "arm64"
                    : arch.equals("amd64") || arch.equals("x86_64") ? "x86_64" : arch;
                String resource = "/windowfix/native/macos-" + arch + "/libwindowfix_menu.dylib";
                try (InputStream input = MacMenuDiagnostics.class.getResourceAsStream(resource)) {
                    if (input == null) {
                        Windowfix.LOGGER.warn("Cocoa menu diagnostics unavailable: native library {} is missing. "
                            + "Build on macOS or set -Dwindowfix.mac.nativeLibrary=/absolute/path/libwindowfix_menu.dylib.", resource);
                        return;
                    }
                    Path library = Files.createTempFile("windowfix-menu-", ".dylib");
                    library.toFile().deleteOnExit();
                    Files.copy(input, library, StandardCopyOption.REPLACE_EXISTING);
                    System.load(library.toAbsolutePath().toString());
                }
            }
            if (!installNative()) {
                throw new IllegalStateException("Cocoa menu observers must be installed on the macOS main thread.");
            }
            available = true;
            state = "no tracked menus";
            Windowfix.LOGGER.info("Installed Cocoa menu tracking diagnostics.");
        } catch (Throwable throwable) {
            Windowfix.LOGGER.warn("Cocoa menu diagnostics unavailable; keeping Java stall diagnostics.", throwable);
        }
    }

    static void installFrameTimer() {
        if (available) {
            try {
                /*? if (>= 26.3) {*/
                if (!installFrameTimerNative()) {
                    throw new IllegalStateException("Cocoa tracking frame timer installation failed.");
                }
                Windowfix.LOGGER.info("Enabled Cocoa tracking frame driver (30 FPS).");
                /*?}*/
            } catch (Throwable throwable) {
                Windowfix.LOGGER.warn("Cocoa tracking frame driver unavailable; keeping diagnostics.", throwable);
            }
        }
    }

    private static native boolean installFrameTimerNative();

    static void poll() {
        if (!available) return;
        String[] records = drainNative();
        if (records.length > 0) state = records[0];
        for (int i = 1; i < records.length; i++) {
            Windowfix.LOGGER.info("[WindowFix] Cocoa menu tracking: {}", records[i]);
        }
    }

    static String state() {
        return state;
    }

    static void stop() {
        if (available) {
            available = false;
            stopNative();
        }
    }

    private static native boolean installNative();
    private static native String[] drainNative();
    private static native void stopNative();
}
