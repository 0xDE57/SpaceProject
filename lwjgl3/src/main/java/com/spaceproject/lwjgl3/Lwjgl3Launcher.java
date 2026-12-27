package com.spaceproject.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Window;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowListener;
import com.spaceproject.SpaceProject;
import com.spaceproject.utility.FocusPause;
import com.spaceproject.utility.KeepAwake;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.Platform;

public class Lwjgl3Launcher {
    public static void main(String[] args) {
        if (StartupHelper.startNewJvmIfRequired()) return; // This handles macOS support and helps on Windows.
        createApplication(args);
    }

    private static Lwjgl3Application createApplication(String[] args) {
        if (Platform.get() == Platform.LINUX) {
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_X11);
        }
        // OS sleep/lock requests while controller playing, policy lives in core KeepAwake
        KeepAwake.register(new DesktopInhibitor());
        return new Lwjgl3Application(new SpaceProject(args), getDefaultConfiguration());
    }

    private static Lwjgl3ApplicationConfiguration getDefaultConfiguration() {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();

        config.setBackBufferConfig(8, 8, 8, 8, 16, 0, 8);
        config.setWindowedMode(1280, 800);
        config.useVsync(true);
        config.setForegroundFPS(0);//disable limit for when vsync off
        config.disableAudio(true); //disable libGDX audio in favor of TuningFork
        
        config.setWindowListener(new Lwjgl3WindowListener() {
            @Override
            public void focusLost() {
                //Gdx.app.log(Lwjgl3Launcher.class.getSimpleName(), "focusLost");
                KeepAwake.setFocused(false);
                FocusPause.onWindowFocusLost();
            }

            @Override
            public void focusGained() {
                //Gdx.app.log(this.getClass().getSimpleName(), "focusGained");
                KeepAwake.setFocused(true);
            }

            @Override
            public void created(Lwjgl3Window window) {
                //Gdx.app.log(this.getClass().getSimpleName(), "created");
            }

            @Override
            public void iconified(boolean isIconified) {
                //Gdx.app.log(this.getClass().getSimpleName(), "iconified");
            }

            @Override
            public void maximized(boolean isMaximized) {
                //Gdx.app.log(this.getClass().getSimpleName(), "maximized");
            }

            @Override
            public boolean closeRequested() {
                Gdx.app.log(this.getClass().getSimpleName(), "closeRequested");
                return true;
            }

            @Override
            public void filesDropped(String[] files) {
                for (String file : files) {
                    Gdx.app.log(this.getClass().getSimpleName(), "file dropped: " + file);
                    //hmm.... 
                    //todo: we could allow player to drop saves? configs? assets?
                    //perhaps drop a csv of points into the geometry debug tool...
                }
            }

            @Override
            public void refreshRequested() {
                //Gdx.app.log(this.getClass().getSimpleName(), "refreshRequested");
            }
        });

        return config;
    }
}
