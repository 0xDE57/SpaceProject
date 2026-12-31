package com.spaceproject.components;

import com.badlogic.ashley.core.Component;
import com.spaceproject.utility.SimpleTimer;

public class BarrelRollComponent implements Component {
    
    public enum FlipState {
        off, left, right
    }
    
    public FlipState flipState;
    
    public SimpleTimer cooldownTimer;
    
    public SimpleTimer animationTimer;
    
    public SimpleTimer boostTimer;
    
    public boolean charging;
    public SimpleTimer chargeTimer;

    //raw charge ratio (0..1) of the last dodge impulse, 0 for a tap dodge; shield bash requires a full charge
    public float lastChargeRatio;

    //direction (radians) of the last dodge impulse, the bash follow-through boosts this way
    public float lastDodgeAngle;
    
    public int revolutions;
    
    public float force;
    
}
