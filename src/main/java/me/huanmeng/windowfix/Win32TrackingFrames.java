package me.huanmeng.windowfix;

import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.windows.User32;

import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;

final class Win32TrackingFrames {
    private static final int FRAME_INTERVAL_MS = 33;

    private final long sendNotifyMessage = User32.getLibrary().getFunctionAddress("SendNotifyMessageW");
    private final int frameMessage = registerFrameMessage();
    private final ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "WindowFix Win32 frame notifications");
        thread.setDaemon(true);
        return thread;
    });

    private Thread pollThread;
    private Runnable frame;
    private Interaction interaction;
    private int nextInteractionId;
    private boolean frameRunning;
    private boolean failed;

    Win32TrackingFrames() {
        executor.setRemoveOnCancelPolicy(true);
        executor.setKeepAliveTime(5, TimeUnit.SECONDS);
        executor.allowCoreThreadTimeOut(true);
    }

    boolean isAvailable() {
        return frameMessage != 0 && sendNotifyMessage != 0L && !failed;
    }

    boolean isFrameRunning() {
        return frameRunning && Thread.currentThread() == pollThread;
    }

    void poll(Runnable poll, Runnable frame) {
        pollThread = Thread.currentThread();
        this.frame = frame;
        try {
            poll.run();
        } finally {
            this.frame = null;
            pollThread = null;
        }
    }

    long track(long hwnd, LongSupplier original) {
        if (Thread.currentThread() != pollThread || frame == null || interaction != null || !isAvailable()) {
            return original.getAsLong();
        }
        Interaction tracking = new Interaction(hwnd, ++nextInteractionId);
        interaction = tracking;
        var notifications = executor.scheduleWithFixedDelay(
            () -> requestFrame(tracking), FRAME_INTERVAL_MS, FRAME_INTERVAL_MS, TimeUnit.MILLISECONDS);
        try {
            return original.getAsLong();
        } finally {
            tracking.active = false;
            notifications.cancel(false);
            interaction = null;
        }
    }

    boolean handleMessage(long hwnd, int message, long token) {
        if (frameMessage == 0 || message != frameMessage) {
            return false;
        }

        Interaction tracking = interaction;
        if (tracking != null && tracking.active && tracking.hwnd == hwnd && tracking.id == token
            && Thread.currentThread() == pollThread && !frameRunning && !failed) {
            frameRunning = true;
            try {
                frame.run();
            } catch (Throwable throwable) {
                failed = true;
                tracking.active = false;
                Windowfix.LOGGER.error("Disabling nested Win32 frame updates after a failure.", throwable);
            } finally {
                frameRunning = false;
                tracking.pending.set(false);
            }
        }
        return true;
    }

    void windowDestroyed(long hwnd) {
        if (interaction != null && interaction.hwnd == hwnd) {
            interaction.active = false;
        }
    }

    private void requestFrame(Interaction tracking) {
        if (tracking.active && tracking.pending.compareAndSet(false, true)) {
            // A sent message reaches the window procedure even when the native loop filters queued input.
            if (JNI.callPPPI(tracking.hwnd, frameMessage, tracking.id, 0L, sendNotifyMessage) == 0) {
                tracking.pending.set(false);
            }
        }
    }

    private static int registerFrameMessage() {
        long register = User32.getLibrary().getFunctionAddress("RegisterWindowMessageW");
        if (register == 0L) {
            return 0;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            return JNI.callPI(MemoryUtil.memAddress(stack.UTF16("WindowFix.TrackingFrame")), register);
        }
    }

    private static final class Interaction {
        private final long hwnd;
        private final long id;
        private final AtomicBoolean pending = new AtomicBoolean();
        private volatile boolean active = true;

        private Interaction(long hwnd, int id) {
            this.hwnd = hwnd;
            this.id = id;
        }
    }
}
