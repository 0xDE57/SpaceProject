package com.spaceproject.components;

import com.badlogic.ashley.core.Component;
import com.spaceproject.utility.SimpleTimer;

public class ControllableComponent implements Component {
    
    //movement
    public boolean moveForward;
    public boolean moveLeft;
    public boolean moveRight;
    public boolean moveBack;
    
    public float movementMultiplier;//analog control [0-1]
    public float angleTargetFace;
    public boolean autoFaceMode;
    
    public float moveAngle;
    public boolean moveDirActive;
    
    //actions
    public boolean attack;
    public boolean changeVehicle;
    public boolean interact;
    public boolean canTransition;
    public boolean dodgeHeld;
    
    //timers
    public SimpleTimer timerVehicle;
    
    public boolean swapWeapon;

    public boolean activelyControlled = true;//flag

}
