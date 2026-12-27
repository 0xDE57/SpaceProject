package com.spaceproject.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.spaceproject.utility.KeepAwake;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.Kernel32;

import java.io.IOException;
import java.util.List;

/**
 * Takes an idle-inhibitor lock from the OS so the machine doesn't sleep while
 * playing with a controller (gamepad events bypass the OS idle timer).
 * <p>
 * Per platform, no extra dependencies needed:
 * <ul>
 * <li>Linux: spawns {@code systemd-inhibit --what=idle} supervising
 * {@code tail -f --pid=<game pid> /dev/null}. The tail watch means the lock is
 * released even if the JVM crashes (orphaned inhibitor would block sleep forever).
 * Works on X11 and Wayland (GNOME/KDE/etc), requires systemd.</li>
 * <li>macOS: spawns {@code caffeinate -di -w <game pid>}, same crash-safe pattern.</li>
 * <li>Windows: calls kernel32 {@code SetThreadExecutionState} through LWJGL's JNI
 * bindings (same style as StartupHelper). The ES_CONTINUOUS flag keeps the
 * request alive until we clear it; if the process dies, the OS drops it anyway.</li>
 * </ul>
 */
public class DesktopInhibitor implements KeepAwake.Inhibitor {

    private final Platform platform = Platform.get();
    private Process helper;

    public DesktopInhibitor() {
        // clean exit path; crash path is covered by the pid-watched helper / OS behavior
        Runtime.getRuntime().addShutdownHook(new Thread(this::release));
    }

    @Override
    public synchronized void acquire() {
        String pid = String.valueOf(ProcessHandle.current().pid());
        List<String> command;
        switch (platform) {
            case WINDOWS:
                WindowsExecutionState.request(true);
                return;
            case MACOSX:
                command = List.of("caffeinate", "-di", "-w", pid);
                break;
            default:
                // linux (and freebsd with systemd): block idle until our process exits
                command = List.of("systemd-inhibit",
                        "--what=idle",
                        "--who=a space project",
                        "--why=game running",
                        "--mode=block",
                        "tail", "-f", "--pid=" + pid, "/dev/null");
                break;
        }

        if (helper != null && helper.isAlive()) return;

        try {
            helper = new ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            log("acquired idle inhibitor: " + String.join(" ", command));
        } catch (IOException | UnsupportedOperationException e) {
            // e.g. non-systemd linux without systemd-inhibit; keep playing, just no lock
            helper = null;
            log("could not start idle inhibitor helper: " + e.getMessage());
        }
    }

    @Override
    public synchronized void release() {
        if (platform == Platform.WINDOWS) {
            WindowsExecutionState.request(false);
            return;
        }

        if (helper != null) {
            // kill supervised tail too, systemd-inhibit may not forward the signal
            helper.descendants().forEach(ProcessHandle::destroy);
            helper.destroy();
            helper = null;
            log("released idle inhibitor");
        }
    }

    private void log(String message) {
        try {
            Gdx.app.log(getClass().getSimpleName(), message);
        } catch (Exception ignored) {
            // shutdown hook may run after Gdx lifecycle ends
            System.err.println(getClass().getSimpleName() + ": " + message);
        }
    }

    // lazily initialized, Kernel32 class loading would fail on non-windows platforms
    private static class WindowsExecutionState {
        private static final int ES_CONTINUOUS = 0x80000000;
        private static final int ES_SYSTEM_REQUIRED = 0x00000001;
        private static final int ES_DISPLAY_REQUIRED = 0x00000002;

        private static final long functionAddress = findAddress();

        private static long findAddress() {
            try {
                return Kernel32.getLibrary().getFunctionAddress("SetThreadExecutionState");
            } catch (Throwable t) {
                return 0;
            }
        }

        static void request(boolean keepAwake) {
            if (functionAddress == 0) return;
            int flags = ES_CONTINUOUS | (keepAwake ? ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED : 0);
            JNI.callI(flags, functionAddress);
        }
    }

}
