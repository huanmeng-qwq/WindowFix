package me.huanmeng.windowfix;

import net.minecraft.client.Minecraft;
/*? if (< 26.3) {*/
/*import org.lwjgl.glfw.GLFW;
*//*?} else {*/
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDLEvents;
/*?}*/
import org.lwjgl.system.MemoryStack;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Experimental macOS event-loop wakeup and stall diagnostics.
 * Enqueuing an event cannot unwind a Cocoa menu-tracking loop or a blocked GPU present.
 */
public final class MacMessageFix {
    private static final long STALL_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final long WAKE_WINDOW_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final Object LOCK = new Object();

    private static volatile long lastTickNanos;
    private static volatile Thread clientThread;
    private static boolean installAttempted;
    private static volatile boolean stopped;
    private static long reportedTickNanos;
    private static ScheduledExecutorService executor;
    private static volatile Runnable cocoaFrame;
    private static volatile boolean cocoaFrameRunning;
    private static volatile boolean frameDriverFailed;
    private static long pollStartedNanos;
    private static Thread pollThread;
    private static long trackingFrames;
    /*? if (>= 26.3) {*/
    private static int emptyEventType = -1;
    /*?}*/

    private MacMessageFix() {
    }

    /** Called on each client tick, after the game has created its window. */
    public static void tryInstall() {
        if (!Windowfix.isMac()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getWindow() == null) {
            return;
        }
        clientThread = Thread.currentThread();
        lastTickNanos = System.nanoTime();
        synchronized (LOCK) {
            if (installAttempted || stopped) {
                return;
            }
            installAttempted = true;
            try {
                /*? if (>= 26.3) {*/
                emptyEventType = SDLEvents.SDL_RegisterEvents(1);
                if (emptyEventType < SDLEvents.SDL_EVENT_USER) {
                    throw new IllegalStateException("SDL_RegisterEvents failed to allocate a wake event.");
                }
                /*?}*/
                MacMenuDiagnostics.install();
                MacMenuDiagnostics.installFrameTimer();
                executor = Executors.newSingleThreadScheduledExecutor(task -> {
                    Thread thread = new Thread(task, "WindowFix macOS event wakeup");
                    thread.setDaemon(true);
                    return thread;
                });
                Runtime.getRuntime().addShutdownHook(new Thread(MacMessageFix::stop, "WindowFix macOS shutdown"));
                executor.scheduleWithFixedDelay(MacMessageFix::checkForStall, 250, 250, TimeUnit.MILLISECONDS);
                Windowfix.LOGGER.info("Enabled experimental macOS event wakeup and client-tick stall diagnostics.");
            } catch (Throwable throwable) {
                stop();
                Windowfix.LOGGER.error("Failed to initialize macOS event wakeup.", throwable);
            }
        }
    }

    private static void checkForStall() {
        synchronized (LOCK) {
            if (stopped) {
                return;
            }
            try {
                MacMenuDiagnostics.poll();
                long tick = lastTickNanos;
                long elapsed = System.nanoTime() - tick;
                if (elapsed < STALL_NANOS) {
                    return;
                }
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft == null || !minecraft.isRunning()) {
                    stop();
                    return;
                }
                if (reportedTickNanos != tick) {
                    reportedTickNanos = tick;
                    Thread thread = clientThread;
                    StringBuilder stack = new StringBuilder();
                    if (thread != null) {
                        for (StackTraceElement frame : thread.getStackTrace()) {
                            stack.append("\n    at ").append(frame);
                        }
                    }
                    Windowfix.LOGGER.warn("macOS client tick has stalled for {} ms; attempting an event wakeup. "
                        + "This can also occur during loading, a debugger pause or shutdown. Cocoa state: {}. Client stack:{}",
                        TimeUnit.NANOSECONDS.toMillis(elapsed), MacMenuDiagnostics.state(), stack);
                }
                // Bound native calls when the game stops ticking, including during shutdown.
                if (elapsed > WAKE_WINDOW_NANOS) {
                    return;
                }
                /*? if (>= 26.3) {*/
                // Keep at most one of our wake events queued while the event pump is blocked.
                if (!SDLEvents.SDL_HasEvent(emptyEventType)) {
                    try (MemoryStack stack = MemoryStack.stackPush()) {
                        SDL_Event event = SDL_Event.calloc(stack).type(emptyEventType);
                        if (!SDLEvents.SDL_PushEvent(event)) {
                            throw new IllegalStateException("SDL_PushEvent rejected the macOS wake event.");
                        }
                    }
                }
                /*?} else {*/
                /*GLFW.glfwPostEmptyEvent();
                *//*?}*/
            } catch (Throwable throwable) {
                stop();
                Windowfix.LOGGER.error("Disabling macOS event wakeup after a failure.", throwable);
            }
        }
    }

    public static boolean canDriveCocoaFrames() {
        return MacMenuDiagnostics.hasFrameTimer() && !stopped && !frameDriverFailed;
    }

    public static void pollWithCocoaFrames(Runnable poll, Runnable frame) {
        boolean driveFrames = canDriveCocoaFrames();
        if (driveFrames) {
            pollStartedNanos = System.nanoTime();
            pollThread = Thread.currentThread();
            trackingFrames = 0;
            cocoaFrame = frame;
        }
        try {
            poll.run();
        } finally {
            if (driveFrames) {
                cocoaFrame = null;
                pollThread = null;
                if (trackingFrames > 0) {
                    Windowfix.LOGGER.info("[WindowFix] Cocoa tracking loop returned after {} frame updates.", trackingFrames);
                }
            }
        }
    }

    public static boolean isCocoaFrameRunning() {
        return cocoaFrameRunning && Thread.currentThread() == pollThread;
    }

    /** Called by the Cocoa timer while AppKit owns the nested tracking loop. */
    static void runCocoaFrame() {
        Runnable frame = cocoaFrame;
        if (frame == null || stopped || cocoaFrameRunning || frameDriverFailed
            || Thread.currentThread() != pollThread
            || System.nanoTime() - pollStartedNanos < TimeUnit.MILLISECONDS.toNanos(50)
            || !Minecraft.getInstance().isRunning()) {
            return;
        }
        cocoaFrameRunning = true;
        try {
            MacMenuDiagnostics.poll();
            frame.run();
            trackingFrames++;
            lastTickNanos = System.nanoTime();
        } catch (Throwable throwable) {
            frameDriverFailed = true;
            Windowfix.LOGGER.error("Cocoa frame callback failed; disabling nested frame updates.", throwable);
            cocoaFrame = null;
        } finally {
            cocoaFrameRunning = false;
        }
    }

    private static void stop() {
        synchronized (LOCK) {
            stopped = true;
            cocoaFrame = null;
            MacMenuDiagnostics.stop();
            if (executor != null) {
                executor.shutdownNow();
            }
        }
    }
}
