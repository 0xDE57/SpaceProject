package com.spaceproject.ui.menu.tabs;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.kotcrab.vis.ui.widget.*;
import com.kotcrab.vis.ui.widget.tabbedpane.Tab;
import com.spaceproject.SpaceProject;
import com.spaceproject.components.ControllableComponent;
import com.spaceproject.config.EngineConfig;
import com.spaceproject.config.EntityConfig;
import com.spaceproject.config.KeyConfig;
import com.spaceproject.math.MyMath;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.systems.CameraSystem;
import com.spaceproject.systems.ControllerInputSystem;
import com.spaceproject.systems.DesktopInputSystem;
import com.spaceproject.systems.HUDSystem;
import com.spaceproject.systems.SoundSystem;
import com.spaceproject.utility.KeepAwake;
import com.spaceproject.utility.Mappers;

//Controller tab?
public class OptionsTab extends Tab {
    private String title;
    private Table content;

    final VisCheckBox toggleFullscreen;
    final VisCheckBox toggleVsync;
    final VisCheckBox toggleMSAA;
    GameScreen game;

    public OptionsTab(String title, GameScreen game) {
        super(false, false);
        this.game = game;
        this.title = title;
        content = new VisTable();
        content.setFillParent(true);
        EngineConfig engineConfig = SpaceProject.configManager.getConfig(EngineConfig.class);
        KeyConfig keyConfig = SpaceProject.configManager.getConfig(KeyConfig.class);

        toggleFullscreen = new VisCheckBox("fullscreen [" + Input.Keys.toString(keyConfig.fullscreen) + "]", Gdx.graphics.isFullscreen());
        toggleFullscreen.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                if (toggleFullscreen.isChecked()) {
                    game.setFullscreen();
                } else {
                    game.setWindowedMode();
                }
            }
        });

        toggleVsync = new VisCheckBox("vsync ["+ Input.Keys.toString(keyConfig.vsync) + "]", engineConfig.vsync);
        toggleVsync.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                game.setVsync(toggleVsync.isChecked());
            }
        });

        toggleMSAA = new VisCheckBox("MSAA ["+ Input.Keys.toString(keyConfig.msaa) + "]", game.isMSAAEnabled());
        toggleMSAA.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                if (toggleMSAA.isChecked()) {
                    game.enableMSAA();
                } else {
                    game.disableMSAA();
                }
                Gdx.app.log(getClass().getSimpleName(), "MSAA: " + game.isMSAAEnabled());
            }
        });

        final VisLabel volumeText = new VisLabel("volume: 100");
        final VisSlider volumeSlider = new VisSlider(0, 1, 0.1f, false);
        volumeSlider.setValue(volumeSlider.getMaxValue());
        volumeSlider.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                float volume = volumeSlider.getValue();
                GameScreen.getEngine().getSystem(SoundSystem.class).setVolume(volume);
                volumeText.setText("volume: " + (MathUtils.isEqual(volume, 0) ? "OFF" : (int)(MyMath.round(volume,1)*100)));
            }
        });


        final VisCheckBox toggleDamageNumbers = new VisCheckBox("show damage numbers (experimental)", HUDSystem.showDamageNumbers);
        toggleDamageNumbers.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                HUDSystem.showDamageNumbers = toggleDamageNumbers.isChecked();
            }
        });

        final VisCheckBox toggleCameraLerp = new VisCheckBox("lerp camera", GameScreen.getEngine().getSystem(CameraSystem.class).isLerp());
        toggleCameraLerp.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                GameScreen.getEngine().getSystem(CameraSystem.class).setLerp(toggleCameraLerp.isChecked());
                //debugCFG.lerpCam = toggleCameraLerp.isChecked();
            }
        });

        final VisCheckBox toggleControllerVibrate = new VisCheckBox("controller vibrate", true);
        toggleControllerVibrate.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                GameScreen.getEngine().getSystem(ControllerInputSystem.class).setVibrateEnable(toggleControllerVibrate.isChecked());
            }
        });

        final VisCheckBox toggleAutoFace = new VisCheckBox("auto face on brake", false);
        toggleAutoFace.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                ImmutableArray<Entity> entities = GameScreen.getEngine().getEntitiesFor(Family.all(ControllableComponent.class).get());
                for (Entity entity : entities) {
                    Mappers.controllable.get(entity).autoFaceMode = toggleAutoFace.isChecked();
                }
            }
        });

        final EntityConfig entityConfig = SpaceProject.configManager.getConfig(EntityConfig.class);
        final VisCheckBox toggleDoubleTapDodge = new VisCheckBox("dodge on double-tap direction", entityConfig.dodgeOnDoubleTap);
        toggleDoubleTapDodge.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                entityConfig.dodgeOnDoubleTap = toggleDoubleTapDodge.isChecked();
                //entityConfig.saveToJson();
            }
        });
        
        final VisCheckBox toggleTwinStick = new VisCheckBox("twin-stick controls", entityConfig.controllerTwinStick);
        toggleTwinStick.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                entityConfig.controllerTwinStick = toggleTwinStick.isChecked();
                //entityConfig.saveToJson();
                //reset stick modifiers so the other scheme starts from a clean state
                GameScreen.getEngine().getSystem(ControllerInputSystem.class).resetControlModes();
            }
        });

        final VisLabel aimFollowDelayText = new VisLabel("auto-face delay: " + entityConfig.aimFollowDelay + "s");
        final VisSlider aimFollowDelaySlider = new VisSlider(0, 5, 0.25f, false);
        aimFollowDelaySlider.setValue(entityConfig.aimFollowDelay);
        aimFollowDelaySlider.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                entityConfig.aimFollowDelay = aimFollowDelaySlider.getValue();
                aimFollowDelayText.setText("auto-face delay: " + entityConfig.aimFollowDelay + "s");
            }
        });

        final VisCheckBox toggleWorldRelative = new VisCheckBox("world-relative movement", entityConfig.keyboardWorldRelative);
        toggleWorldRelative.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                entityConfig.keyboardWorldRelative = toggleWorldRelative.isChecked();
                //entityConfig.saveToJson();
                //clear derived movement flags so the other mode starts from a clean state
                GameScreen.getEngine().getSystem(DesktopInputSystem.class).resetMovementState();
            }
        });

        // controller input doesn't reset the OS idle timer, let user choose how aggressively to inhibit sleep
        final VisRadioButton keepAwakeOff = new VisRadioButton("never");
        final VisRadioButton keepAwakeAlways = new VisRadioButton("always");
        final VisRadioButton keepAwakeFocused = new VisRadioButton("when focused");
        final ButtonGroup<VisRadioButton> keepAwakeGroup = new ButtonGroup<>();
        keepAwakeGroup.add(keepAwakeOff);
        keepAwakeGroup.add(keepAwakeAlways);
        keepAwakeGroup.add(keepAwakeFocused);
        keepAwakeGroup.uncheckAll();
        if (engineConfig.keepAwake == KeepAwake.Mode.ALWAYS) {
            keepAwakeAlways.setChecked(true);
        } else if (engineConfig.keepAwake == KeepAwake.Mode.OFF) {
            keepAwakeOff.setChecked(true);
        } else {
            keepAwakeFocused.setChecked(true);
        }
        ChangeListener keepAwakeListener = new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                engineConfig.keepAwake = keepAwakeAlways.isChecked() ? KeepAwake.Mode.ALWAYS
                        : keepAwakeOff.isChecked() ? KeepAwake.Mode.OFF
                        : KeepAwake.Mode.WHEN_FOCUSED;
                KeepAwake.setMode(engineConfig.keepAwake);
                //engineConfig.saveToJson();
            }
        };
        keepAwakeOff.addListener(keepAwakeListener);
        keepAwakeAlways.addListener(keepAwakeListener);
        keepAwakeFocused.addListener(keepAwakeListener);

        final VisCheckBox togglePauseUnfocused = new VisCheckBox("pause when unfocused", engineConfig.pauseWhenLostFocus);
        togglePauseUnfocused.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, Actor actor) {
                engineConfig.pauseWhenLostFocus = togglePauseUnfocused.isChecked();
                //engineConfig.saveToJson();
            }
        });


        content.add(volumeText).padTop(6).row();
        content.add(volumeSlider).fillX().padBottom(6).row();
        content.add(toggleFullscreen).left().row();
        content.add(toggleVsync).left().row();
        content.add(toggleMSAA).left().row();
        int pad = 10;
        //getContentTable().add(new Separator()).fillX().padTop(pad).padBottom(pad).row();
        //getContentTable().add(new Separator()).fillX().padTop(pad).padBottom(pad).row();
        content.add(toggleDamageNumbers).left().row();
        content.add(toggleCameraLerp).left().row();
        content.add(toggleControllerVibrate).left().row();
        content.add(toggleAutoFace).left().row();
        content.add(toggleDoubleTapDodge).left().row();
        content.add(toggleTwinStick).left().row();
        content.add(aimFollowDelayText).padTop(6).row();
        content.add(aimFollowDelaySlider).fillX().padBottom(6).row();
        content.add(toggleWorldRelative).left().row();
        content.add(togglePauseUnfocused).left().row();
        content.add(new VisLabel("prevent sleep while playing")).padTop(6).row();
        VisTable keepAwakeRow = new VisTable();
        keepAwakeRow.add(keepAwakeOff).padRight(12);
        keepAwakeRow.add(keepAwakeAlways).padRight(12);
        keepAwakeRow.add(keepAwakeFocused);
        content.add(keepAwakeRow).left().row();
        content.pack();

        /*
        getContentTable().addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                updateSettings();
                return super.touchDown(event, x, y, pointer, button);
            }
        });*/
    }

    public void updateSettings() {
        toggleFullscreen.setChecked(Gdx.graphics.isFullscreen());
        toggleMSAA.setChecked(game.isMSAAEnabled());
        //toggleVsync.setChecked(game.getVsync());
        toggleVsync.setChecked(SpaceProject.configManager.getConfig(EngineConfig.class).vsync);
    }

    @Override
    public void onShow() {
        super.onShow();
        updateSettings();
    }

    @Override
    public String getTabTitle() {
        return title;
    }

    @Override
    public Table getContentTable() {
        return content;
    }

}
