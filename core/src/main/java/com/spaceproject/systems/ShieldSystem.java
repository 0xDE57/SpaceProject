package com.spaceproject.systems;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.Fixture;
import com.spaceproject.components.*;
import com.spaceproject.generation.BodyBuilder;
import com.spaceproject.math.MyMath;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.utility.Mappers;

public class ShieldSystem extends IteratingSystem {

    public ShieldSystem() {
        super(Family.all(ShieldComponent.class).get());
    }

    /** shield is up and protecting: regular, overheating, or supercharged */
    public static boolean isActive(ShieldComponent shield) {
        return shield != null &&
            (shield.state == ShieldComponent.State.on 
            || shield.state == ShieldComponent.State.overheat
            || shield.state == ShieldComponent.State.supercharged);
    }
    
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        ShieldComponent shield = Mappers.shield.get(entity);
        
        //don't allow shield activation while hyperdrive active
        HyperDriveComponent hyperDrive = Mappers.hyper.get(entity);
        if (hyperDrive != null && hyperDrive.state == HyperDriveComponent.State.on) {
            if (isActive(shield)) {
                disengage(entity, shield);
            }
            if (shield.state != ShieldComponent.State.broken) {
                shield.radius = 0;
                shield.state = ShieldComponent.State.off;
            }
            shield.activate = false;
            shield.bashing = false;
        }
        SoundSystem soundSys = getEngine().getSystem(SoundSystem.class);
        SoundComponent sound = Mappers.sound.get(entity);
        ControlFocusComponent controlFocus = Mappers.controlFocus.get(entity);

        //supercharged ram spent the charge: shatter the shield, deferred here from the physics callback
        if (shield.smashBreak) {
            shield.smashBreak = false;
            if (isActive(shield)) { //skip if already dropped this frame, fixture is gone
                breakShield(entity, shield);
            }
        }

        updateCooldown(shield, deltaTime);
        checkOverheatBreak(entity, shield);
        
        switch (shield.state) {
            case off:
                if (shield.activate) {
                    engage(entity, shield);
                }
    
                //stop loop if entity is controlled player
                if (controlFocus != null) {
                    soundSys.shieldAmbient(sound, false);
                }
                break;
            case on:
            case supercharged:
                if (!shield.activate) {
                    disengage(entity, shield);
                }
    
                //start loop if entity is controlled player
                if (controlFocus != null) {
                    soundSys.shieldAmbient(sound, true);
                }
                break;
            case charge:
                if (!shield.activate) {
                    //cancel: bash heat never reached a full charge, dump it now
                    shield.bashing = false;
                    vent(entity, shield, 1f);
                    shield.state = ShieldComponent.State.discharge;
                    break;
                }
                
                //charge: gain energy
                shield.radius = shield.maxRadius * shield.animTimer.ratio();
                if (shield.radius == shield.maxRadius || shield.animTimer.canDoEvent()) {
                    shield.bashing = false;
                    shield.state = ShieldComponent.State.on;
                    
                    //add shield fixture to body for protection
                    Body body = Mappers.physics.get(entity).body;
                    BodyBuilder.addShieldFixtureToBody(body, shield.maxRadius);
    
                    //if entity is controlled player
                    if (controlFocus != null) {
                        soundSys.shieldOn();
                    }
                }
                break;
            case discharge:
                if (shield.activate && shield.heat < shield.engageHeatLockout) {
                    engage(entity, shield);
                    break;
                }
                
                //discharge: lose energy
                shield.radius = shield.maxRadius * (1 - shield.animTimer.ratio());
                if (shield.radius <= 0 || shield.animTimer.canDoEvent()) {
                    //any heat left after a break stays in the shield: lockout holds until it cools,
                    //and star radiation keeps reheating it, so a broken shield cannot reform inside a star
                    shield.state = ShieldComponent.State.off;
                }
                break;
            case overheat:
                if (!shield.activate) {
                    disengage(entity, shield);
                }
    
                if (controlFocus != null) {
                    soundSys.shieldAmbient(sound, true);
                }
                break;
            case broken:
                //shield gone dark: must finish cooling down, and star radiation keeps reheating it
                if (GameScreen.getGameTimeCurrent() >= shield.brokenDeadline
                        && shield.heat < shield.engageHeatLockout) {
                    shield.state = ShieldComponent.State.off;
                }
                break;
        }
    }

    private void updateCooldown(ShieldComponent shield, float deltaTime) {
        if (shield.heat == 0) return;

        //a stable supercharge or an overheat countdown holds its charge, not radiated away
        if (shield.state == ShieldComponent.State.supercharged || shield.state == ShieldComponent.State.overheat) return;

        shield.heat -= shield.cooldownRate * deltaTime;
        if (shield.heat < 0) shield.heat = 0;
    }

    private void checkOverheatBreak(Entity entity, ShieldComponent shield) {
        if (shield.state != ShieldComponent.State.overheat) return;
        if (!shield.activate) return; //released in time, vents clean
        if (GameScreen.getGameTimeCurrent() < shield.overheatDeadline) return;

        breakShield(entity, shield);
    }

    private void breakShield(Entity entity, ShieldComponent shield) {
        //shield shatters: half the energy vents outward, the rest stays in the shield as lockout heat
        float scorchedHeat = shield.heat * 0.5f;
        vent(entity, shield, 0.5f);

        SoundSystem sound = getEngine().getSystem(SoundSystem.class);
        sound.shieldImpact(2);
        removeShieldFixture(entity);
        shield.state = ShieldComponent.State.broken;
        shield.radius = 0;
        shield.brokenDeadline = GameScreen.getGameTimeCurrent() + shield.brokenDuration;
        shield.heat = scorchedHeat;

        if (Mappers.controlFocus.get(entity) != null) {
            sound.shieldOff();
        }
    }

    private void engage(Entity entity, ShieldComponent shield) {
        //locked out while still hot from a break, until cooled below threshold
        if (shield.heat >= shield.engageHeatLockout) return;

        float shieldReactivateThreshold = 0.3f;
        
        //reactivate if still enough charge
        if (shield.animTimer.ratio() >= shieldReactivateThreshold) {
            shield.animTimer.flipRatio();
        } else {
            shield.animTimer.reset();
        }
        
        shield.state = ShieldComponent.State.charge;

        //shield bash: activated right after a fully charged dodge impulse
        BarrelRollComponent roll = Mappers.barrelRoll.get(entity);
        boolean freshDodge = roll != null && roll.boostTimer != null
                && GameScreen.getGameTimeCurrent() - roll.boostTimer.getLastEvent() <= shield.bashWindow
                && roll.lastChargeRatio >= shield.bashChargeThreshold;
        if (freshDodge) {
            startBash(entity, shield, roll);
        }
    }

    private void startBash(Entity entity, ShieldComponent shield, BarrelRollComponent roll) {
        shield.bashing = true;
        roll.lastChargeRatio = 0; //one fully charged dodge buys exactly one bash lunge
        //a pending dodge charge is kept: it releases after the shield drops

        //follow-through lunge: second impulse continuing the dodge release direction
        Body body = Mappers.physics.get(entity).body;
        float force = roll.force * shield.bashForceMultiplier;
        body.applyLinearImpulse(MyMath.vector(roll.lastDodgeAngle, force), body.getPosition(), true);
        //keep the engine tint burning through the bash
        roll.boostTimer.reset();

        //friction of the lunge slams the shield to max heat, burned into the first hit or vented on drop
        shield.heat = 1f;
    }

    private void vent(Entity entity, ShieldComponent shield, float efficiency) {
        float energy = (shield.heat + shield.overHeat) * efficiency;
        shield.overHeat = 0;
        shield.heat = 0;
        if (energy <= 0) return;

        //excess charge bleeds into the cannon as decaying bonus damage
        CannonComponent cannon = Mappers.cannon.get(entity);
        if (cannon != null) {
            cannon.overcharge = Math.min(cannon.overcharge + shield.ventWeaponCharge * energy, 1f);
        }

        //and refunds dodge cooldown: heat back into kinetics
        BarrelRollComponent roll = Mappers.barrelRoll.get(entity);
        if (roll != null && roll.cooldownTimer != null && !roll.cooldownTimer.canDoEvent()) {
            roll.cooldownTimer.setRatio(Math.max(roll.cooldownTimer.ratio() - shield.ventDodgeRefund * energy, 0));
        }
    }

    private void disengage(Entity entity, ShieldComponent shield) {
        //stored heat is dumped into the surroundings on drop
        vent(entity, shield, 1f);
        
        shield.state = ShieldComponent.State.discharge;
        
        //destroy shield fixture
        removeShieldFixture(entity);
        
        shield.animTimer.flipRatio();
        
        //if entity is controlled player
        ControlFocusComponent controlFocus = Mappers.controlFocus.get(entity);
        if (controlFocus != null) {
            SoundSystem sound = getEngine().getSystem(SoundSystem.class);
            sound.shieldOff();
        }
    }

    private void removeShieldFixture(Entity entity) {
        Body body = entity.getComponent(PhysicsComponent.class).body;
        Fixture circleFixture = body.getFixtureList().get(body.getFixtureList().size - 1);
        body.destroyFixture(circleFixture);
    }
    
}
