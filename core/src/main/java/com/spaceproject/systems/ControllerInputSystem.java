package com.spaceproject.systems;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.controllers.Controller;
import com.badlogic.gdx.controllers.ControllerListener;
import com.badlogic.gdx.controllers.Controllers;
import com.badlogic.gdx.math.MathUtils;
import com.spaceproject.SpaceProject;
import com.spaceproject.components.*;
import com.spaceproject.config.EntityConfig;
import com.spaceproject.math.MyMath;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.ui.menu.GameMenu;
import com.spaceproject.utility.DoubleTapDetector;
import com.spaceproject.utility.Mappers;
import com.spaceproject.utility.SimpleTimer;

public class ControllerInputSystem extends EntitySystem implements ControllerListener {
    
    private final boolean debugInput = false;

    private boolean vibrate = true;
    private float leftStickHorAxis;
    private float leftStickVertAxis;
    private float rightStickHorAxis;
    private float rightStickVertAxis;
    private float l2, r2;
    private final float stickDeadzone = 0.5f;
    private final float triggerDeadZone = 0.1f;
    private final SimpleTimer cameraDelayTimer = new SimpleTimer(400);
    
    private final EntityConfig entityCFG = SpaceProject.configManager.getConfig(EntityConfig.class);
    private final long doubleTapTime = 300;
    private final DoubleTapDetector doubleTapLeft = new DoubleTapDetector(doubleTapTime);
    private final DoubleTapDetector doubleTapRight = new DoubleTapDetector(doubleTapTime);
    private final SimpleTimer doubleTapLeftTrigger = new SimpleTimer(200);
    private int tapCounterLeftTrigger = 0;
    
    private boolean aimModifierHeld = false;//modifier mode: hold L3 to rotate facing without thrust
    private boolean stickVisualFlags = false;//left stick owns moveLeft/moveRight/moveBack visuals, don't clobber L1/R1 buttons
    private boolean leftStickHeld = false;//L3 click state, for both-stick-click camera reset
    private boolean rightStickHeld = false;//R3 click state
    private float leftStickHoldTime = 0;//seconds held, tap vs hold zoom
    private float rightStickHoldTime = 0;
    private boolean stickCameraResetFired = false;//suppress tap-step once a both-click reset has fired
    private final DoubleTapDetector stickClickLeft = new DoubleTapDetector(doubleTapTime);//double click L3, reset camera
    private final DoubleTapDetector stickClickRight = new DoubleTapDetector(doubleTapTime);//double click R3, reset camera
    private static final float ZOOM_HOLD_TIME = 0.2f;//seconds before a stick click hold becomes smooth zoom
    private static final float SMOOTH_ZOOM_RATE = 1.5f;//relative zoom change per second while holding
    private boolean autoFacing = true;//twin-stick: facing tracks travel direction, until the aim stick takes over
    private float followCharge = 0;//seconds of thrusting without aiming/firing, fills toward entityCFG.aimFollowDelay

    private ImmutableArray<Entity> players;
    
    @Override
    public void addedToEngine(Engine engine) {
        Controllers.addListener(this);
        
        for (Controller controller : Controllers.getControllers()) {
            logControllerStatus(controller, "Detected", true);
        }
        
        players = engine.getEntitiesFor(Family.all(ControlFocusComponent.class, ControllableComponent.class).get());
    }
    
    @Override
    public void removedFromEngine(Engine engine) {
        Controllers.removeListener(this);
    }
    
    @Override
    public void connected(Controller controller) {
        logControllerStatus(controller, "Connected", true);
    }
    
    @Override
    public void disconnected(Controller controller) {
        logControllerStatus(controller, "Disconnected", false);
        //stick may have been held when unplugged, clear movement flags
        resetControlModes();
    }
    
    @Override
    public void update(float deltaTime) {
        super.update(deltaTime);

        if (GameScreen.isPaused()) return;

        if (!entityCFG.controllerTwinStick && Math.abs(rightStickVertAxis) >= stickDeadzone) {
            //modifier mode: right stick is free, keep zoom on right stick vertical
            if (cameraDelayTimer.tryEvent()) {
                if (rightStickVertAxis >= 0) {
                    getEngine().getSystem(CameraSystem.class).zoomOut();
                } else {
                    getEngine().getSystem(CameraSystem.class).zoomIn();
                }
            }
        }
        
        //twin-stick auto-face: facing tracks travel direction, once engaged it holds through firing;
        //only the aim stick takes over. re-engagement needs entityCFG.aimFollowDelay of thrusting,
        //which neither firing nor idling accumulates. gated on controller focus, else this would
        //hijack facing from the mouse when keyboard world-relative movement sets moveDirActive
        if (entityCFG.controllerTwinStick && getEngine().getSystem(DesktopInputSystem.class).getControllerHasFocus() && players.size() > 0) {
            ControllableComponent control = Mappers.controllable.get(players.first());
            float rightDist = Math.abs(MyMath.distance(0, 0, rightStickHorAxis, rightStickVertAxis));
            if (rightDist >= stickDeadzone) {
                //aim stick takes over
                autoFacing = false;
                followCharge = 0;
            } else if (autoFacing) {
                if (control.moveDirActive) {
                    control.angleTargetFace = control.moveAngle;
                    updateMoveVisuals(control, control.moveAngle);
                }
            } else if (control.attack) {
                //don't engage auto-face while firing
                followCharge = 0;
            } else if (control.moveDirActive) {
                followCharge += deltaTime;
                if (followCharge >= entityCFG.aimFollowDelay) {
                    autoFacing = true;
                }
            }
            //no thrust and not firing: charge and facing both hold where the player left them
            
            //held stick click glides the zoom smoothly, taps step a level (handled on button up)
            if (leftStickHeld && !rightStickHeld) {
                leftStickHoldTime += deltaTime;
                if (leftStickHoldTime > ZOOM_HOLD_TIME) {
                    getEngine().getSystem(CameraSystem.class).smoothZoom(-SMOOTH_ZOOM_RATE, deltaTime);
                    stickClickLeft.cancel();
                }
            }
            if (rightStickHeld && !leftStickHeld) {
                rightStickHoldTime += deltaTime;
                if (rightStickHoldTime > ZOOM_HOLD_TIME) {
                    getEngine().getSystem(CameraSystem.class).smoothZoom(SMOOTH_ZOOM_RATE, deltaTime);
                    stickClickRight.cancel();
                }
            }
        }
    }
    
    /** Engine jet/roll visuals, derived from move vector relative to facing. */
    private void updateMoveVisuals(ControllableComponent control, float moveAngle) {
        ShipControlSystem.updateMoveVisuals(control, moveAngle);
        stickVisualFlags = true;
    }
    
    private boolean playerControls(Controller controller, int buttonCode, boolean buttonDown) {
        if (debugInput) {
            logInput(controller, buttonCode, buttonDown);
        }

        getEngine().getSystem(DesktopInputSystem.class).setFocusToController();

        //toggle menu
        if (buttonCode == controller.getMapping().buttonStart) {
            if (buttonDown) {
                GameMenu menu = getEngine().getSystem(HUDSystem.class).getGameMenu();
                if (!menu.isVisible()) {
                    menu.show();
                } else {
                    menu.close();
                }
            }
            return true;
        }

        if (GameScreen.isPaused()) return false;

        if (players.size() == 0) {
            ImmutableArray<Entity> respawnEntities = getEngine().getEntitiesFor(Family.all(RespawnComponent.class).get());
            if (respawnEntities.size() != 0) {
                PlayerSpawnSystem spawnSystem = getEngine().getSystem(PlayerSpawnSystem.class);
                if (spawnSystem != null) {
                    spawnSystem.pan(respawnEntities.first());
                }
            }
            return false;
        }
        
        Entity player = players.first();
        ControllableComponent control = Mappers.controllable.get(player);
        
        if (buttonCode == controller.getMapping().buttonA) {
            BarrelRollComponent barrelRoll = Mappers.barrelRoll.get(player);
            control.dodgeHeld = buttonDown;
            if (buttonDown) {
                control.movementMultiplier = 1;

                HyperDriveComponent hyper = Mappers.hyper.get(player);
                if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
                    HyperDriveSystem.disengageHyperDrive(player, hyper);
                }
                
                //hold to charge the dodge impulse, released on button up
                if (barrelRoll != null) {
                    BarrelRollSystem.startDodgeCharge(player, barrelRoll);
                }
            } else {
                //release dodge in current movement direction, forward when neutral
                if (barrelRoll != null) {
                    BarrelRollSystem.releaseDodgeCharge(player, barrelRoll, dodgeAngleOffset(control));
                }
            }
            
            DashComponent dash = Mappers.dash.get(player);
            if (dash != null) {
                dash.activate = buttonDown;
            }
            return true;
        }
        
        if (buttonCode == controller.getMapping().buttonB) {
            HyperDriveComponent hyperDrive = Mappers.hyper.get(player);
            if (hyperDrive != null) {
                hyperDrive.activate = buttonDown;
                return true;
            }
        }
        
        if (buttonCode == controller.getMapping().buttonY) {
            control.changeVehicle = buttonDown;
            return true;
        }
        
        if (buttonCode == controller.getMapping().buttonX) {
            control.moveBack = buttonDown;
            return true;
        }
    
        if (buttonCode == controller.getMapping().buttonDpadRight) {
            control.swapWeapon = buttonDown;
            return true;
        }
        
        if (buttonCode == controller.getMapping().buttonDpadDown) {
            control.interact = buttonDown;
            return true;
        }
        
        if (buttonCode == controller.getMapping().buttonR1) {
            control.movementMultiplier = 1;
            control.moveRight = buttonDown;
            
            if (!buttonDown && entityCFG.dodgeOnDoubleTap && doubleTapRight.tapped()) {
                //double tap right, dodge right
                BarrelRollComponent barrelRoll = Mappers.barrelRoll.get(player);
                if (barrelRoll != null) {
                    BarrelRollSystem.dodge(player, barrelRoll, -MathUtils.PI / 2);
                }
            }
            if (buttonDown) {
                HyperDriveComponent hyper = Mappers.hyper.get(player);
                if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
                    HyperDriveSystem.disengageHyperDrive(player, hyper);
                }
            }
            return true;
        }
        
        if (buttonCode == controller.getMapping().buttonL1) {
            control.movementMultiplier = 1;
            control.moveLeft = buttonDown;
    
            if (!buttonDown && entityCFG.dodgeOnDoubleTap && doubleTapLeft.tapped()) {
                //double tap left, dodge left
                BarrelRollComponent barrelRoll = Mappers.barrelRoll.get(player);
                if (barrelRoll != null) {
                    BarrelRollSystem.dodge(player, barrelRoll, MathUtils.PI / 2);
                }
            }
            if (buttonDown) {
                HyperDriveComponent hyper = Mappers.hyper.get(player);
                if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
                    HyperDriveSystem.disengageHyperDrive(player, hyper);
                }
            }
            return true;
        }
        
        //stick clicks: in twin-stick mode L3 zooms in, R3 zooms out, both together resets the camera
        boolean leftStickClick = buttonCode == controller.getMapping().buttonLeftStick;
        boolean rightStickClick = buttonCode == controller.getMapping().buttonRightStick;
        if (leftStickClick) {
            leftStickHeld = buttonDown;
        }
        if (rightStickClick) {
            rightStickHeld = buttonDown;
        }
        
        if (entityCFG.controllerTwinStick && (leftStickClick || rightStickClick)) {
            if (buttonDown) {
                if (leftStickHeld && rightStickHeld) {
                    stickCameraResetFired = true;
                    GameScreen.resetRotation();
                    getEngine().getSystem(CameraSystem.class).setZoomToDefault(player);
                } else if (leftStickClick) {
                    leftStickHoldTime = 0;
                } else {
                    rightStickHoldTime = 0;
                }
            } else {
                //released before the hold threshold: double click resets the camera, single click steps zoom
                DoubleTapDetector clickDetector = leftStickClick ? stickClickLeft : stickClickRight;
                float holdTime = leftStickClick ? leftStickHoldTime : rightStickHoldTime;
                if (leftStickClick) {
                    leftStickHoldTime = 0;
                } else {
                    rightStickHoldTime = 0;
                }
                if (!stickCameraResetFired && holdTime <= ZOOM_HOLD_TIME) {
                    CameraSystem cameraSystem = getEngine().getSystem(CameraSystem.class);
                    if (clickDetector.tapped()) {
                        GameScreen.resetRotation();
                        cameraSystem.setZoomToDefault(player);
                    } else if (leftStickClick) {
                        cameraSystem.zoomIn();
                    } else {
                        cameraSystem.zoomOut();
                    }
                }
                if (!leftStickHeld && !rightStickHeld) {
                    stickCameraResetFired = false;
                }
            }
            return true;
        }
        
        //modifier mode: hold L3 to rotate facing without engaging thrust
        if (leftStickClick) {
            aimModifierHeld = buttonDown;
            return true;
        }
        
        //reset cam
        if (rightStickClick && buttonDown) {
            GameScreen.resetRotation();
            getEngine().getSystem(CameraSystem.class).autoZoom(player);
            return true;
        }

        return false;
    }
    
    @Override
    public boolean buttonDown(Controller controller, int buttonCode) {
        return playerControls(controller, buttonCode, true);
    }
    
    @Override
    public boolean buttonUp(Controller controller, int buttonCode) {
        return playerControls(controller, buttonCode, false);
    }

    boolean r2Hold = false;
    @Override
    public boolean axisMoved(Controller controller, int axisCode, float value) {
        if (debugInput) {
            logAxis(controller, axisCode, value);
        }

        //always update axis cache, even when paused or dead: else releasing the trigger during
        //death leaves r2 cached high, and the first axis event after respawn re-triggers attack
        if (axisCode == controller.getMapping().axisLeftX) {
            leftStickHorAxis = value;
        }
        if (axisCode == controller.getMapping().axisLeftY) {
            leftStickVertAxis = value;
        }
        if (axisCode == controller.getMapping().axisRightX) {
            rightStickHorAxis = value;
        }
        if (axisCode == controller.getMapping().axisRightY) {
            rightStickVertAxis = value;
        }
        //controller.getMapping().buttonL2 = ?
        if (axisCode == 4 /*controller.getMapping().buttonL2*/) {
            l2 = value;
        }
        if (axisCode == 5 /* controller.getMapping().buttonR2*/) {
            r2 = value;
        }
        
        if (GameScreen.isPaused()) return false;
        if (players.size() == 0) return false;
        
        Entity player = players.first();
        ControllableComponent control = Mappers.controllable.get(player);
        DesktopInputSystem desktopInput = getEngine().getSystem(DesktopInputSystem.class);
        if (r2 > triggerDeadZone) {
            desktopInput.setFocusToController();
            control.attack = true;
            
            CannonComponent cannon = Mappers.cannon.get(player);
            if (cannon != null) {
                cannon.multiplier = r2;
            }

            LaserComponent laser = Mappers.laser.get(player);
            if (laser != null) {
                laser.state = LaserComponent.State.on;
            }

            TractorBeamComponent tractorBeam = Mappers.tractor.get(player);
            if (tractorBeam != null) {
                if (!r2Hold) {
                    r2Hold = true;
                    //check double tap
                    tapCounterLeftTrigger++;
                    if (tapCounterLeftTrigger == 1) {
                        //single tap
                        doubleTapLeftTrigger.reset();
                        tractorBeam.state = tractorBeam.mode;
                    } else {
                        //double tap
                        tapCounterLeftTrigger = 0;
                        //toggle between push and pull
                        tractorBeam.state = tractorBeam.mode == TractorBeamComponent.State.push ? TractorBeamComponent.State.pull : TractorBeamComponent.State.push;
                    }
                    tractorBeam.mode = tractorBeam.state; //always update state
                }
            }
            //timeout
            if (doubleTapLeftTrigger.canDoEvent()) {
                tapCounterLeftTrigger = 0;
            }
        } else {
            //todo: bug, stick drift and minor inputs seem to be interfering with mouse input
            if (desktopInput.getControllerHasFocus()) {
                r2Hold = false;

                control.attack = false;

                LaserComponent laser = Mappers.laser.get(player);
                if (laser != null) {
                    laser.state = LaserComponent.State.off;
                }

                TractorBeamComponent tractorBeam = Mappers.tractor.get(player);
                if (tractorBeam != null) {
                    tractorBeam.state = TractorBeamComponent.State.off;
                }
            }
        }
    
        ShieldComponent shield = Mappers.shield.get(player);
        if (shield != null) {
            if (l2 > triggerDeadZone) {
                shield.activate = true;
                desktopInput.setFocusToController();
            } else {
                shield.activate = false;
            }
        }
        
        float dist = Math.abs(MyMath.distance(0, 0, leftStickHorAxis, leftStickVertAxis));
        boolean twinStick = entityCFG.controllerTwinStick;
        if (dist >= stickDeadzone) {
            control.movementMultiplier = MathUtils.clamp(dist, 0, 1);
            float stickAngle = MyMath.angleTo(0, 0, leftStickHorAxis, -leftStickVertAxis);
            if (twinStick && Mappers.vehicle.get(player) != null) {
                //thrust along stick vector, independent of facing (ships only)
                control.moveAngle = stickAngle;
                control.moveDirActive = true;
                updateMoveVisuals(control, stickAngle);
                //facing follow (if any) is handled per-frame in update() via autoFacing/followCharge
            } else {
                //face stick direction, and thrust forward unless the aim modifier is held
                control.angleTargetFace = stickAngle;
                control.moveForward = !aimModifierHeld;
            }
            
            //notify desktop system that controller has current focus
            desktopInput.setFocusToController();
        } else {
            control.moveDirActive = false;
            if (desktopInput.getControllerHasFocus()) {
                control.moveForward = false;
            }
            if (stickVisualFlags) {
                control.moveLeft = false;
                control.moveRight = false;
                control.moveBack = false;
                stickVisualFlags = false;
            }
        }

        float distRight = Math.abs(MyMath.distance(0, 0, rightStickHorAxis, rightStickVertAxis));
        if (distRight >= stickDeadzone) {
            if (twinStick) {
                //aim: face right stick direction, holds last angle when released
                control.angleTargetFace = MyMath.angleTo(0, 0, rightStickHorAxis, -rightStickVertAxis);
                autoFacing = false;
                followCharge = 0;
            }
            //notify desktop system that controller has current focus
            desktopInput.setFocusToController();
        }

        return false;
    }
    
    /** Dodge/charge-release direction relative to facing: move stick vector in twin-stick mode, else movement keys. */
    private float dodgeAngleOffset(ControllableComponent control) {
        if (entityCFG.controllerTwinStick && control.moveDirActive) {
            //twin-stick: dodge along the move stick vector, relative to facing
            return control.moveAngle - control.angleTargetFace;
        }
        return ShipControlSystem.movementAngleOffset(control);
    }
    
    private void logControllerStatus(Controller controller, String status, boolean connected) {
        //todo: bug in jampad?
        // canVibrate() <-- null when disconnecting controller
        /* Exception in thread "main" java.lang.NullPointerException
	        at com.badlogic.gdx.controllers.desktop.support.JamepadController.canVibrate(JamepadController.java:173)
	        at com.spaceproject.systems.ControllerInputSystem.logController(ControllerInputSystem.java:73)
	        at com.spaceproject.systems.ControllerInputSystem.disconnected(ControllerInputSystem.java:69)
	        at com.badlogic.gdx.controllers.desktop.support.CompositeControllerListener.disconnected(CompositeControllerListener.java:21)
	        at com.badlogic.gdx.controllers.desktop.support.CompositeControllerListener.disconnected(CompositeControllerListener.java:21)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadController.setDisconnected(JamepadController.java:90)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadController.getButton(JamepadController.java:55)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadController.updateButtonsState(JamepadController.java:137)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadController.update(JamepadController.java:105)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadControllerMonitor.update(JamepadControllerMonitor.java:52)
	        at com.badlogic.gdx.controllers.desktop.support.JamepadControllerMonitor.run(JamepadControllerMonitor.java:26)
	        at com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application.loop(Lwjgl3Application.java:208)
	        at com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application.<init>(Lwjgl3Application.java:166)
	        at com.spaceproject.desktop.DesktopLauncher.main(DesktopLauncher.java:16)
        * */
        
        boolean canVibrate = false;
        if (connected) {
            canVibrate = controller.canVibrate();
        }
        
        String info = status + ": '" + controller.getName()
                + "' id:[" + controller.getUniqueId()
                + "] index:" + controller.getPlayerIndex()
                + " power:" + controller.getPowerLevel()
                + " vibrate:" + canVibrate;
        Gdx.app.log(getClass().getSimpleName(), info);
    }
    
    private void logInput(Controller controller, int buttonCode, boolean buttonDown) {
        String info = controller.getName() + ": ["+ buttonCode + "] " + buttonDown;
        Gdx.app.debug(getClass().getSimpleName(), info);
    }
    
    private void logAxis(Controller controller, int axisCode, float value) {
        String info = controller.getName() + ": ["+ axisCode + "] " + value;
        Gdx.app.debug(getClass().getSimpleName(), info);
    }
    
    public void vibrate(int durationMS, float strength) {
        if (!vibrate) return;

        Controller controller = Controllers.getCurrent();
        if (controller == null || !controller.canVibrate()) {
            return;
        }
        //strength range: 0.0 - 1.0
        controller.startVibration(durationMS, strength);
    }

    public void setVibrateEnable(boolean checked) {
        vibrate = checked;
    }
    
    /** Clear mode-specific modifiers, called when the control scheme is switched. */
    public void resetControlModes() {
        //stick/trigger may have been held when unplugged or switched, don't let stale values persist
        leftStickHorAxis = 0;
        leftStickVertAxis = 0;
        rightStickHorAxis = 0;
        rightStickVertAxis = 0;
        l2 = 0;
        r2 = 0;
        r2Hold = false;
        aimModifierHeld = false;
        autoFacing = true;
        followCharge = 0;
        leftStickHeld = false;
        rightStickHeld = false;
        leftStickHoldTime = 0;
        rightStickHoldTime = 0;
        stickCameraResetFired = false;
        stickClickLeft.cancel();
        stickClickRight.cancel();
        if (stickVisualFlags) {
            stickVisualFlags = false;
            if (players.size() > 0) {
                ControllableComponent control = Mappers.controllable.get(players.first());
                control.moveDirActive = false;
                control.moveLeft = false;
                control.moveRight = false;
                control.moveBack = false;
            }
        }
    }

}
