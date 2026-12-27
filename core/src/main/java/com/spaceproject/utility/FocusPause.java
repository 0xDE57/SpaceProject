package com.spaceproject.utility;

import com.badlogic.gdx.Screen;
import com.spaceproject.SpaceProject;
import com.spaceproject.config.EngineConfig;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.screens.MyScreenAdapter;
import com.spaceproject.systems.HUDSystem;
import com.spaceproject.ui.menu.GameMenu;

/**
 * Optionally brings up the pause menu when the OS window loses focus,
 * driven by the window focus callbacks in the lwjgl3 launcher (backend's
 * config.pauseWhenLostFocus cannot be toggled after startup).
 * <p>
 * Uses the same path as the ESC hotkey: GameMenu.show() also pauses the
 * simulation. Nothing auto-resumes on focus regained; the menu stays up
 * and the player closes it to resume, same as any manual pause.
 */
public class FocusPause {

    public static void onWindowFocusLost() {
        if (MyScreenAdapter.game == null || SpaceProject.configManager == null) return;

        EngineConfig engineConfig = SpaceProject.configManager.getConfig(EngineConfig.class);
        if (!engineConfig.pauseWhenLostFocus) return;

        Screen screen = MyScreenAdapter.game.getScreen();
        if (!(screen instanceof GameScreen)) return;

        GameMenu gameMenu = getGameMenu();
        if (gameMenu == null || gameMenu.isVisible()) return;

        gameMenu.show();
    }

    private static GameMenu getGameMenu() {
        HUDSystem hud = GameScreen.getEngine().getSystem(HUDSystem.class);
        return hud == null ? null : hud.getGameMenu();
    }

}
