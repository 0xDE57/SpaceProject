package com.spaceproject.utility;

/**
 * Prevents the OS from going idle/sleep while playing with a controller.
 * Gamepad input bypasses the OS input stack (X11/Wayland never sees it), so the
 * idle timer is never reset and the machine sleeps mid-game. Instead of faking
 * key-presses, we take an idle-inhibitor lock from the OS.
 * <p>
 * This class holds the policy (mode + window focus + in game). The actual platform lock is
 * implemented by the backend, which registers an {@link Inhibitor} at startup
 * (see lwjgl3 DesktopInhibitor).
 */
public class KeepAwake {

    public enum Mode {
        OFF,
        ALWAYS,
        WHEN_FOCUSED,
    }

    public interface Inhibitor {
        void acquire();
        void release();
    }

    private static Inhibitor inhibitor;
    // null until config mode applied at startup, stay inert until then
    private static Mode mode;
    // assume focused at startup, window focus callbacks only fire on change
    private static boolean focused = true;
    // only inhibit sleep while actually playing, title/menus don't count
    private static boolean inGame;
    // menu-open pause releases the lock in WHEN_FOCUSED, ALWAYS ignores it
    private static boolean paused;
    private static boolean holding;


    public static void register(Inhibitor implementation) {
        inhibitor = implementation;
        apply();
    }

    public static void setMode(Mode selected) {
        mode = selected;
        apply();
    }

    public static void setFocused(boolean hasFocus) {
        focused = hasFocus;
        apply();
    }

    public static void setInGame(boolean playing) {
        inGame = playing;
        apply();
    }

    public static void setPaused(boolean isPaused) {
        paused = isPaused;
        apply();
    }

    // take/release the lock when the policy changed, backend drives setMode() from config and setFocused() from window focus callbacks
    private static void apply() {
        if (inhibitor == null || mode == null) return;

        boolean shouldHold = inGame && (mode == Mode.ALWAYS || (mode == Mode.WHEN_FOCUSED && focused && !paused));
        if (shouldHold && !holding) {
            inhibitor.acquire();
            holding = true;
        } else if (!shouldHold && holding) {
            inhibitor.release();
            holding = false;
        }
    }

}
