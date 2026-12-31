package com.spaceproject.config;


public class EntityConfig extends Config {
    //TODO: find better way to do entity config + generation

    //character
    public float characterHealth;
    public float characterWalkSpeed;
    
    //control
    public long dodgeCooldown;
    public long controlTimerVehicle;
    public boolean dodgeOnDoubleTap;
    //public boolean dodgeOnDodgeKey;
    public boolean controllerTwinStick;
    public boolean keyboardWorldRelative;
    //seconds of thrusting before twin-stick auto-face re-engages after the aim stick takes over
    public float aimFollowDelay;
    
    //ship
    public int shipSizeMin;
    public int shipSizeMax;
    public float shipHealth;
    public float engineThrust;
    public float hyperSpeed;
    public float dodgeForce;
    public long dodgeAnimationTimer;
    public long dodgeBoostTimer;
    public long dodgeChargeTime;
    public float dodgeChargeMaxRatio;
    public int cannonSize;
    public int cannonAmmo;
    public int cannonDamage;
    public long cannonFireRate;
    public long cannonRechargeRate;
    public float cannonVelocity;
    public long shrinkGrowAnimTime;
    
    
    
    @Override
    public void loadDefault() {
        characterHealth = 100;
        characterWalkSpeed = 200f;
        
        controlTimerVehicle = 1000;
        dodgeOnDoubleTap = true;
        //dodgeOnDodgeKey = true;
        controllerTwinStick = true;
        keyboardWorldRelative = false;
        aimFollowDelay = 1f;
        
        shipSizeMin = 10/2;
        shipSizeMax = 36/2;
        shipHealth = 200;
        engineThrust = 3000;
        hyperSpeed = 2000;
        dodgeCooldown = 500;
        dodgeAnimationTimer = 475;
        dodgeBoostTimer = 300;
        dodgeForce = 8f;
        dodgeChargeTime = 600;
        dodgeChargeMaxRatio = 2.5f;
        cannonSize = 1;
        cannonAmmo = 5;
        cannonDamage = 5;
        cannonFireRate = 200;
        cannonRechargeRate = 1000;
        cannonVelocity = 80;
        shrinkGrowAnimTime = 2500;
    }
    
}
