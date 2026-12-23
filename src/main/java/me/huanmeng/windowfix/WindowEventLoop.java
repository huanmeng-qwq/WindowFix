package me.huanmeng.windowfix;

/** Keeps native event polling and game frames from reentering one another. */
public final class WindowEventLoop {
    /*? if (< 26.1) {*/
    /*private static Thread glfwFrameThread;
    *//*?}*/

    private WindowEventLoop() {
    }

    public static boolean canDriveTrackingFrames() {
        return WindowMixinPlugin.WINDOWS
            ? Win32MessageFix.canDriveTrackingFrames() : MacMessageFix.canDriveCocoaFrames();
    }

    public static boolean isTrackingFrameRunning() {
        return WindowMixinPlugin.WINDOWS
            ? Win32MessageFix.isTrackingFrameRunning() : MacMessageFix.isCocoaFrameRunning();
    }

    public static void poll(Runnable poll, Runnable frame) {
        if (WindowMixinPlugin.WINDOWS) {
            Win32MessageFix.pollWithTrackingFrames(poll, frame);
        } else {
            MacMessageFix.pollWithCocoaFrames(poll, frame);
        }
    }

    /*? if (< 26.1) {*/
    /*public static void runWithDeferredGlfwEvents(Runnable frame) {
        glfwFrameThread = Thread.currentThread();
        try {
            frame.run();
        } finally {
            glfwFrameThread = null;
        }
    }

    public static boolean isDeferringGlfwEvents() {
        return Thread.currentThread() == glfwFrameThread;
    }
    *//*?}*/
}
