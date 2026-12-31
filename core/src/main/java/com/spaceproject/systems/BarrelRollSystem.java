package com.spaceproject.systems;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.physics.box2d.Body;
import com.spaceproject.SpaceProject;
import com.spaceproject.components.BarrelRollComponent;
import com.spaceproject.components.ControllableComponent;
import com.spaceproject.components.HyperDriveComponent;
import com.spaceproject.components.ShieldComponent;
import com.spaceproject.components.Sprite3DComponent;
import com.spaceproject.components.TransformComponent;
import com.spaceproject.config.EntityConfig;
import com.spaceproject.math.MyMath;
import com.spaceproject.utility.Mappers;

public class BarrelRollSystem extends IteratingSystem {
    
    private static final EntityConfig entityCFG = SpaceProject.configManager.getConfig(EntityConfig.class);
    
    private final Interpolation animInterpolation = Interpolation.pow2;
    private final float strafeMaxRollAngle = 40 * MathUtils.degRad;
    private final float strafeRollSpeed = 4f;
    private final float hyperRollSpeed = 20;
    
    public BarrelRollSystem() {
        super(Family.all(Sprite3DComponent.class).get());
    }
    
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        Sprite3DComponent sprite3D = Mappers.sprite3D.get(entity);
        ControllableComponent control = Mappers.controllable.get(entity);
    
        float rollAmount = strafeRollSpeed * deltaTime;
    
        //clamp within
        //DebugSystem.addDebugText(sprite3D.renderable.angle + "", 10, 10);
        float s = 360 * MathUtils.degRad;
        if (sprite3D.renderable.angle > s) {
            sprite3D.renderable.angle -= s;
        }
        if (sprite3D.renderable.angle < -s) {
            sprite3D.renderable.angle += s;
        }
        
        BarrelRollComponent rollComp = Mappers.barrelRoll.get(entity);
        
        //don't allow dodging while shield is active
        ShieldComponent shield = Mappers.shield.get(entity);
        if (ShieldSystem.isActive(shield)) {
            //a pending charge is kept alive while shield is up, it releases after shield drops
            //continue to stabilize while shield active
            stabilizeRoll(sprite3D, rollAmount);
            return;
        }
        
        //force roll while hyperdrive active
        HyperDriveComponent hyper = Mappers.hyper.get(entity);
        if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
            cancelDodgeCharge(rollComp);
            sprite3D.renderable.angle += hyperRollSpeed * deltaTime;
            //and don't allow dodge while hyper so exit here
            return;
        }
        
        //barrel roll
        if (rollComp != null) {
            //auto-start the charge if the dodge input is still held once cooldown finishes, no re-press needed
            if (control != null && control.dodgeHeld && !rollComp.charging) {
                startDodgeCharge(entity, rollComp);
            }
            if (rollComp.flipState != BarrelRollComponent.FlipState.off) {
                barrelRoll(sprite3D, rollComp);
                return;
            }
        }
        
        //strafe roll
        if (control != null) {
            if (control.moveLeft) {
                rollLeft(sprite3D, rollAmount);
            }
            if (control.moveRight) {
                rollRight(sprite3D, rollAmount);
            }
            if (!control.moveLeft && !control.moveRight) {
                stabilizeRoll(sprite3D, rollAmount);
            }
        } else  {
            stabilizeRoll(sprite3D, rollAmount);
        }
    }
    
    private void rollLeft(Sprite3DComponent sprite3D, float roll) {
        sprite3D.renderable.angle += roll;
        //if (sprite3D.renderable.angle)
        //sprite3D.renderable.angle = MathUtils.clamp(sprite3D.renderable.angle, -strafeMaxRollAngle, strafeMaxRollAngle);
    }
    
    private void rollRight(Sprite3DComponent sprite3D, float roll) {
        sprite3D.renderable.angle -= roll;
        //sprite3D.renderable.angle = MathUtils.clamp(sprite3D.renderable.angle, -strafeMaxRollAngle, strafeMaxRollAngle);
    }
    
    private void stabilizeRoll(Sprite3DComponent sprite3D, float roll) {
        //if (sprite3D.renderable.angle == 0) return;
        
        if (sprite3D.renderable.angle < 0) {
            sprite3D.renderable.angle += roll;
        }
        if (sprite3D.renderable.angle > 0) {
            sprite3D.renderable.angle -= roll;
        }
    }
    
    /**
     * Omnidirectional dodge impulse.
     * @param angleOffset impulse direction relative to ship facing, 0 = forward, MathUtils.PI/2 = left, -MathUtils.PI/2 = right, MathUtils.PI = back
     */
    public static void dodge(Entity entity, BarrelRollComponent roll, float angleOffset) {
        if (roll.charging) {
            //a charged dodge is pending, its release applies the impulse
            return;
        }
        if (tryConsumeCooldown(roll)) {
            roll.lastChargeRatio = 0; //a tap dodge can't arm a shield bash
            applyDodgeImpulse(entity, roll, angleOffset, roll.force);
        }
    }
    
    /**
     * Begin holding to charge a dodge impulse. Pair with releaseDodgeCharge on button/key release.
     * @return false if charging was not allowed (on cooldown, shield active, hyperdrive engaged, or already charging)
     */
    public static boolean startDodgeCharge(Entity entity, BarrelRollComponent roll) {
        if (roll.charging) {
            return false;
        }
        //don't charge while shield is active
        ShieldComponent shield = Mappers.shield.get(entity);
        if (ShieldSystem.isActive(shield)) {
            return false;
        }
        //don't charge while hyperdrive active
        HyperDriveComponent hyper = Mappers.hyper.get(entity);
        if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
            return false;
        }
        if (!roll.cooldownTimer.canDoEvent()) {
            return false;
        }
        roll.charging = true;
        roll.chargeTimer.reset();
        return true;
    }
    
    /**
     * Release a charged dodge: impulse scales from normal force (empty charge) to force * dodgeChargeMaxRatio (full charge).
     * Uses a late-loaded squared curve so holding too early gives little bonus while a full charge pays off.
     * Cooldown is extended by the same ratio as the impulse.
     * @param angleOffset impulse direction relative to ship facing, see dodge()
     */
    public static void releaseDodgeCharge(Entity entity, BarrelRollComponent roll, float angleOffset) {
        if (!roll.charging) {
            return;
        }
        ShieldComponent shield = Mappers.shield.get(entity);
        if (ShieldSystem.isActive(shield)) {
            //can't fire while shield is up: the charge is kept and releases on the next release after shield drops
            return;
        }
        roll.charging = false;
        if (!tryConsumeCooldown(roll)) {
            return;
        }
        float charge = roll.chargeTimer.ratio();
        roll.lastChargeRatio = charge; //raw ratio, shield bash gates on a full charge
        charge = charge * charge;
        float multiplier = 1f + (entityCFG.dodgeChargeMaxRatio - 1f) * charge;
        applyDodgeImpulse(entity, roll, angleOffset, roll.force * multiplier);
        
        //cooldown extended by the same ratio as the impulse
        long scaledCooldown = (long) (entityCFG.dodgeCooldown * multiplier);
        roll.cooldownTimer.setInterval(scaledCooldown, true);
    }
    
    /** Abort a pending charge without firing or consuming the cooldown. */
    public static void cancelDodgeCharge(BarrelRollComponent roll) {
        if (roll != null) {
            roll.charging = false;
        }
    }
    
    /** True while a charged dodge is being held, used to tint engine effects. */
    public static boolean isCharging(BarrelRollComponent roll) {
        return roll != null && roll.charging;
    }
    
    /** Ring ratio for HUD: grows 0→1 while charging, shrinks 1→0 during cooldown, 0 when ready. */
    public static float indicatorRatio(BarrelRollComponent roll) {
        if (roll == null) {
            return 0f;
        }
        if (roll.charging) {
            return roll.chargeTimer.ratio();
        }
        if (!roll.cooldownTimer.canDoEvent()) {
            return 1f - roll.cooldownTimer.ratio();
        }
        return 0f;
    }
    
    /** Consume the dodge cooldown, restoring the base interval after a charged release extended it. */
    private static boolean tryConsumeCooldown(BarrelRollComponent roll) {
        if (!roll.cooldownTimer.canDoEvent()) {
            return false;
        }
        if (roll.cooldownTimer.getInterval() != entityCFG.dodgeCooldown) {
            roll.cooldownTimer.setInterval(entityCFG.dodgeCooldown, false);
        }
        roll.cooldownTimer.reset();
        return true;
    }
    
    private static void applyDodgeImpulse(Entity entity, BarrelRollComponent roll, float angleOffset, float force) {
        //don't allow roll or dodge while hyperdrive active
        HyperDriveComponent hyper = Mappers.hyper.get(entity);
        if (hyper != null && hyper.state == HyperDriveComponent.State.on) {
            Gdx.app.debug(BarrelRollSystem.class.getSimpleName(), "barrel roll cancelled due to hyperdrive");
            return;
        }
        
        //snap to angle to bypass rotation lerp to make dodge feel better/more responsive
        TransformComponent transform = Mappers.transform.get(entity);
        ControllableComponent control = Mappers.controllable.get(entity);
        transform.rotation = control.angleTargetFace;
        Body body = Mappers.physics.get(entity).body;
        body.setAngularVelocity(0);
        body.setTransform(body.getPosition(), transform.rotation);
        
        //apply impulse in any direction relative to ship facing
        float direction = transform.rotation + angleOffset;
        roll.lastDodgeAngle = direction;
        body.applyLinearImpulse(MyMath.vector(direction, force), body.getPosition(), true);
    
        //tint engine fire purple during dodge
        if (roll.boostTimer != null) {
            roll.boostTimer.reset();
        }
    
        //set roll animation when the impulse has a sideways component relative to facing
        float lateral = MathUtils.sin(angleOffset);
        if (Math.abs(lateral) > 0.25f) {
            roll.flipState = lateral > 0 ? BarrelRollComponent.FlipState.left : BarrelRollComponent.FlipState.right;
            roll.animationTimer.reset();
        }
    }
    
    /** True briefly after a dodge impulse, used to tint engine effects. */
    public static boolean isDodgeActive(BarrelRollComponent roll) {
        return roll != null && roll.boostTimer != null && !roll.boostTimer.canDoEvent();
    }
    
    private void barrelRoll(Sprite3DComponent sprite3D, BarrelRollComponent rollComp) {
        //reset
        if (rollComp.animationTimer.canDoEvent()) {
            rollComp.flipState = BarrelRollComponent.FlipState.off;
            sprite3D.renderable.angle = 0;
            return;
        }
    
        float rotation = MathUtils.PI2 * rollComp.revolutions;
        switch (rollComp.flipState) {
            case left:
                sprite3D.renderable.angle = animInterpolation.apply(rotation, 0, rollComp.animationTimer.ratio());
                break;
            case right:
                sprite3D.renderable.angle = animInterpolation.apply(0, rotation, rollComp.animationTimer.ratio());
                break;
        }
    }
    
}
