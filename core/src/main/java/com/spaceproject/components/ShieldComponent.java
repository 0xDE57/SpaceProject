package com.spaceproject.components;

import com.badlogic.ashley.core.Component;
import com.spaceproject.utility.SimpleTimer;

public class ShieldComponent implements Component {

    public enum State { off, on, charge, discharge, overheat, broken, supercharged }
    
    public State state = State.off;
    
    public boolean activate;
    
    public long lastHit;
    
    public float radius;
    
    public float maxRadius;
    
    public SimpleTimer animTimer;

    public float heat;

    public float overHeat;

    public float heatResistance;

    public float cooldownRate;
    
    public float impactMultiplier;

    //shield bash: activated right after a dodge impulse
    public long bashWindow = 600;
    public float bashChargeThreshold = 0.90f;
    public float bashForceMultiplier = 3f;
    public float blastDamage = 100f;

    public long brokenDuration = 3000;
    public float engageHeatLockout = 0.25f;

    //star heat: pinned at max heat, the shield overheats and shatters if not dropped
    public float starBurnDelay = 2f;
    public float starHeatRate = 0.002f;

    //supercharge: upgrade unlock, star charge (not bash) locks a stable full charge (State.supercharged) until dropped
    public boolean superchargeUnlocked;
    public float bashDamageMultiplier = 10f;

    //vented heat becomes work: weapon charge + dodge refund
    public float ventWeaponCharge = 0.5f;
    public float ventDodgeRefund = 0.5f;

    //runtime
    public boolean bashing;
    public boolean smashBreak;
    public long overheatDeadline;
    public long overheatSpan;
    public long brokenDeadline;

}
