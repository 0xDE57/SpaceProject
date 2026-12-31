package com.spaceproject.systems;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.*;
import com.badlogic.gdx.utils.Array;
import com.spaceproject.SpaceProject;
import com.spaceproject.components.*;
import com.spaceproject.config.DebugConfig;
import com.spaceproject.config.KeyConfig;
import com.spaceproject.generation.BodyBuilder;
import com.spaceproject.math.MyMath;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.utility.DebugUtil;
import com.spaceproject.utility.ECSUtil;
import com.spaceproject.utility.Mappers;
import com.spaceproject.utility.SimpleTimer;

/**
 * NOTE: while this not a system itself, its behavior is directly linked to the {@link Box2DPhysicsSystem}
 */
public class Box2DContactListener implements ContactListener {
    
    private final Engine engine;

    private final int asteroidDamageThreshold = 15000; //impulse threshold to apply damage caused by impact
    private final float asteroidBreakOrbitThreshold = 250;
    private final float vehicleDamageThreshold = 15; //impulse threshold to apply damage to vehicles
    private final float vehicleDamageMultiplier = 1f;
    private final float impactMultiplier = 0.1f; //how much damage relative to impulse
    private final float heatDamageRate = 400f;// how quickly stars to damage to health
    private float peakImpulse = 0; //highest recorded impact, stat just to gauge
    
    public Box2DContactListener(Engine engine) {
        this.engine = engine;
    }
    
    //region contact
    @Override
    public void beginContact(Contact contact) {
        Object dataA = contact.getFixtureA().getBody().getUserData();
        Object dataB = contact.getFixtureB().getBody().getUserData();
        if (dataA == null || dataB == null) return;

        onCollision(contact, (Entity) dataA, (Entity) dataB);
    }
    
    private void onCollision(Contact contact, Entity a, Entity b) {
        //check damage collision
        if (!contact.getFixtureA().isSensor()) {
            HealthComponent healthA = Mappers.health.get(a);
            if (healthA != null) {
                DamageComponent damageB = Mappers.damage.get(b);
                if (damageB != null) {
                    handleDamage(contact, b, a, damageB, healthA, contact.getFixtureA().getBody());
                    return;
                }
            }
        }
        if (!contact.getFixtureB().isSensor()) {
            HealthComponent healthB = Mappers.health.get(b);
            if (healthB != null) {
                DamageComponent damageA = Mappers.damage.get(a);
                if (damageA != null) {
                    handleDamage(contact, a, b, damageA, healthB, contact.getFixtureB().getBody());
                    return;
                }
            }
        }
        //check item collision
        ItemComponent itemDropA = Mappers.item.get(a);
        if (itemDropA != null) {
            CargoComponent cargoB = Mappers.cargo.get(b);
            if (cargoB != null) {
                collectItemDrop(contact.getFixtureB(), cargoB, a, b);
                return;
            }
        }
        ItemComponent itemDropB = Mappers.item.get(b);
        if (itemDropB != null) {
            CargoComponent cargoA = Mappers.cargo.get(a);
            if (cargoA != null) {
                collectItemDrop(contact.getFixtureA(), cargoA, b, a);
                return;
            }
        }
        //check space station dock with ship
        VehicleComponent vehicleA = Mappers.vehicle.get(a);
        if (vehicleA != null) {
            SpaceStationComponent stationB = Mappers.spaceStation.get(b);
            if (stationB != null) {
                engine.getSystem(SpaceStationSystem.class).dock(contact.getFixtureA(), contact.getFixtureB(), a, b);
                return;
            }
        }
        VehicleComponent vehicleB = Mappers.vehicle.get(b);
        if (vehicleB != null) {
            SpaceStationComponent stationA = Mappers.spaceStation.get(a);
            if (stationA != null) {
                engine.getSystem(SpaceStationSystem.class).dock(contact.getFixtureB(), contact.getFixtureA(), b, a);
            }
        }
    }
    
    private void handleDamage(Contact contact, Entity damageEntity, Entity attackedEntity, DamageComponent damageComponent, HealthComponent health, Body damagedBody) {
        if (damageComponent.source == attackedEntity) {
            //Gdx.app.debug(getClass().getSimpleName(), "ignore damage to self");
            return; //ignore self-inflicted damage
        }

        AIComponent ai = Mappers.AI.get(attackedEntity);
        if (ai != null) {
            //focus camera on target
            //attackedEntity.add(new CamTargetComponent());
            //focus ai on player
            ai.attackTarget = damageComponent.source;
            ai.state = AIComponent.State.attack;
        } /*else if (Mappers.controlFocus.get(damageEntity) != null) {
            //someone attacked player, focus on enemy
            damageEntity.add(new CamTargetComponent());
        }*/
        
        //check for shield
        ShieldComponent shieldComp = Mappers.shield.get(attackedEntity);
        if (ShieldSystem.isActive(shieldComp)) {
            //todo: "break effect", sound effect, particle effect
            //shieldComp.state == ShieldComponent.State.break;??
            return;
        }
        
        //add roll to hit body
        Sprite3DComponent sprite3D = Mappers.sprite3D.get(attackedEntity);
        if (sprite3D != null) {
            float roll = 50 * MathUtils.degRad;
            sprite3D.renderable.angle += MathUtils.randomBoolean() ? roll : -roll;
        }
        
        //do damage
        damage(engine, attackedEntity, damageComponent.source, damageComponent.damage, contact, damagedBody);

        //fx
        explodeProjectile(contact, attackedEntity, health);
        
        //remove projectile
        damageEntity.add(new RemoveComponent());
    }

    Color cacheColor = new Color();
    private void explodeProjectile(Contact contact, Entity attackedEntity, HealthComponent health) {
        cacheColor.set(Color.WHITE);
        AsteroidComponent asteroid = Mappers.asteroid.get(attackedEntity);
        if (asteroid != null) {
            engine.getSystem(SoundSystem.class).asteroidHit(health.health / health.maxHealth);
            cacheColor.set(asteroid.color);
        }
        //we only need the first point in this case
        Vector2 pos = contact.getWorldManifold().getPoints()[0];
        //transfer velocity from object hit
        Vector2 vel = Mappers.physics.get(attackedEntity).body.getLinearVelocity();
        ProjectileHitRenderSystem.hit(pos.x, pos.y, vel.x, vel.y, cacheColor);
    }
    
    private void collectItemDrop(Fixture collectorFixture, CargoComponent cargo, Entity item, Entity collector) {
        if (collectorFixture.getUserData() != null && (int)collectorFixture.getUserData() != BodyBuilder.SHIP_INNER_SENSOR_ID)
            return;
        
        //collect
        int itemId = Mappers.item.get(item).resource.getId();
        int quantity = 1;
        if (cargo.inventory.containsKey(itemId)) {
            int currentQuantity = cargo.inventory.get(itemId);
            quantity = currentQuantity + quantity;
        }
        cargo.inventory.put(itemId, quantity);
        cargo.lastCollectTime = GameScreen.getGameTimeCurrent();
        item.add(new RemoveComponent());

        StatsComponent stats = Mappers.stat.get(collector);
        if (stats != null) {
            stats.resourcesCollected++;
        }
        
        engine.getSystem(SoundSystem.class).pickup();
    }

    @Override
    public void endContact(Contact contact) {}
    
    /** NOTE: Must be updated per physics step to retain accurate world and time step!
     * kind of a pseudo entity system to keep physics stepping and collision management separate. */
    public void updateActiveContacts(World world, float timeStep) {
        for (Contact contact : world.getContactList()) {
            if (!contact.isTouching()) continue;
            
            Object dataA = contact.getFixtureA().getBody().getUserData();
            Object dataB = contact.getFixtureB().getBody().getUserData();
            if (dataA == null || dataB == null) continue;
            
            Entity entityA = (Entity) dataA;
            Entity entityB = (Entity) dataB;
            
            //active heat damage
            StarComponent starA = Mappers.star.get(entityA);
            if (starA != null) {
                doActiveHeatDamage(contact.getFixtureB(), entityA, entityB, timeStep);
            }
            StarComponent starB = Mappers.star.get(entityB);
            if (starB != null) {
                doActiveHeatDamage(contact.getFixtureA(), entityB, entityA, timeStep);
            }
            //active item movement
            ItemComponent itemDropA = Mappers.item.get(entityA);
            if (itemDropA != null) {
                updateItemAttraction(contact.getFixtureA().getBody(), contact.getFixtureB().getBody(), entityB, timeStep);
            }
            ItemComponent itemDropB = Mappers.item.get(entityB);
            if (itemDropB != null) {
                updateItemAttraction(contact.getFixtureB().getBody(), contact.getFixtureA().getBody(), entityA, timeStep);
            }
        }
    }
    
    private void doActiveHeatDamage(Fixture burningFixture, Entity starEntity, Entity burningEntity, float timeStep) {
        if (burningFixture.isSensor()) {
            //check if item
            if (Mappers.item.get(burningEntity) != null) {
                burningEntity.add(new RemoveComponent());
            }
            return; //only burn bodies
        }

        //calculate heat damage dps
        float damage = heatDamageRate * timeStep;

        //shield protects from damage
        ShieldComponent shield = Mappers.shield.get(burningEntity);
        if (shield != null) {
            //radiation soaks into the shield emitter whether up or down: no cooling the shield while in the star
            shield.heat += damage * shield.starHeatRate * (1.0f - shield.heatResistance);
            if (shield.heat > 1) {
                shield.overHeat += shield.heat - 1;
                shield.heat = 1f;
            }
            if (ShieldSystem.isActive(shield)) {
                if (shield.state == ShieldComponent.State.on && shield.heat >= 1f) {
                    if (shield.superchargeUnlocked) {
                        //star charge supercharges the shield: stable hold, immune to overheat until dropped, rammed asteroids shatter
                        shield.state = ShieldComponent.State.supercharged;
                    } else {
                        //pinned at max heat in the star, shield overheats and shatters if not dropped in time
                        shield.state = ShieldComponent.State.overheat;
                        shield.overheatSpan = (long) (shield.starBurnDelay * 1000);
                        shield.overheatDeadline = GameScreen.getGameTimeCurrent() + shield.overheatSpan;
                    }
                }
                return; //protected while up
            }
            //shield is down or broken hot: fall through, hull burns
        }

        //do damage
        HealthComponent healthComponent = damage(engine, burningEntity, starEntity, damage, burningFixture.getBody().getPosition(), burningFixture.getBody());

        //destroy other body if has damage payload. eg: projectile
        if (healthComponent == null) {
            if (Mappers.damage.get(burningEntity) != null) {
                //todo: burn projectile. sizzle / burn sound fx + smoke particle effect
                burningEntity.add(new RemoveComponent());
            }
        }
    }

    private void updateItemAttraction(Body body, Body collectorBody, Entity entityCollector, float timeStep) {
        CargoComponent cargoCollector = Mappers.cargo.get(entityCollector);
        if (cargoCollector == null) return;

        Vector2 collectorPos = collectorBody.getPosition();//do same here with other body
        Vector2 itemPos = body.getPosition();
        float angleRad = MyMath.angleTo(itemPos, collectorPos);
        float distance = collectorPos.dst2(itemPos);
        float magnitude = distance * distance * timeStep;
        body.applyForceToCenter(MyMath.vector(angleRad, magnitude), true);
    }
    //endregion
    
    //region solve
    @Override
    public void preSolve(Contact contact, Manifold oldManifold) {}
    
    @Override
    public void postSolve(Contact contact, ContactImpulse impulse) {
        Object dataA = contact.getFixtureA().getBody().getUserData();
        Object dataB = contact.getFixtureB().getBody().getUserData();
        if (dataA == null || dataB == null) return;
        
        Entity entityA = (Entity) dataA;
        Entity entityB = (Entity) dataB;
        
        //get largest impulse from impulse resolution
        float maxImpulse = 0;
        for (float normal : impulse.getNormalImpulses()) {
            maxImpulse = Math.max(maxImpulse, normal);
        }
        peakImpulse = Math.max(maxImpulse, peakImpulse);
        
        //check for asteroid
        AsteroidComponent asteroidA = Mappers.asteroid.get(entityA);
        if (asteroidA != null) {
            asteroidImpact(entityA, entityB, asteroidA, contact, maxImpulse, contact.getFixtureA().getBody());
        }
        AsteroidComponent asteroidB = Mappers.asteroid.get(entityB);
        if (asteroidB != null) {
            asteroidImpact(entityB, entityA, asteroidB, contact, maxImpulse, contact.getFixtureB().getBody());
        }
        //check for vehicle
        VehicleComponent vehicleA = Mappers.vehicle.get(entityA);
        if (vehicleA != null) {
            vehicleImpact(entityA, entityB, contact, maxImpulse, contact.getFixtureA().getBody());
        }
        VehicleComponent vehicleB = Mappers.vehicle.get(entityB);
        if (vehicleB != null) {
            vehicleImpact(entityB, entityA, contact, maxImpulse, contact.getFixtureB().getBody());
        }
    }
    
    private void asteroidImpact(Entity impactedEntity, Entity asteroidEntity, AsteroidComponent asteroid, Contact contact, float impulse, Body body) {
        if (impulse > asteroidBreakOrbitThreshold) {
            if (asteroid.parentOrbitBody != null) {
                AsteroidBeltComponent circumstellar = Mappers.asteroidBelt.get(asteroid.parentOrbitBody);
                //if (circumstellar.spawnTimer != null && circumstellar.spawnTimer.canDoEvent()) {
                if (circumstellar.spawned == circumstellar.maxSpawn) {
                    asteroid.parentOrbitBody = null;
                    //Gdx.app.debug(this.getClass().getSimpleName(), "ASTEROID knocked out of orbit: " + impulse);
                }
            }
        }
        
        if (impulse > asteroidDamageThreshold) {
            //calc damage relative to size of bodies and how hard impact impulse was
            float relativeDamage = (impulse * impactMultiplier) * asteroid.area;
            damage(engine, impactedEntity, asteroidEntity, relativeDamage, contact, body);
        }
    }
    
    private void vehicleImpact(Entity entity, Entity otherBody, Contact contact, float impulse, Body body) {
        DamageComponent damageComponent = Mappers.damage.get(otherBody);
        if (damageComponent != null && damageComponent.source == entity) {
            //Gdx.app.debug(getClass().getSimpleName(), "ignore damage to self");
            return;
        }

        //calc damage relative to how hard impact impulse was
        float relativeDamage = (impulse * vehicleDamageMultiplier);
        
        SoundSystem sound = engine.getSystem(SoundSystem.class);
        
        //don't apply damage while shield active
        ShieldComponent shield = Mappers.shield.get(entity);
        if (ShieldSystem.isActive(shield)) {
            long timestamp = GameScreen.getGameTimeCurrent();
            shield.lastHit = timestamp;
            if (impulse > vehicleDamageThreshold) {
                //todo: apply damage saved as heat
                //shield.heat += relativeDamage * 0.0001f; //shield.heatResistance;
                if (shield.heat > 1) {
                    shield.overHeat += shield.heat - 1;
                    shield.heat = 1f;
                }
            }
            //todo: break shield if impact is hard enough
            //int shieldBreakThreshold = 500;
            //if (impulse > shieldBreakThreshold) {
            // break shield effect animation
            // }
            if (impulse > 1) {
                sound.shieldImpact(impulse / vehicleDamageThreshold * 2);
                Gdx.app.debug(getClass().getSimpleName(),"shield protect from: " + relativeDamage);
            }

            AsteroidComponent asteroid = Mappers.asteroid.get(otherBody);
            if (asteroid != null) {
                asteroid.lastShieldHit = timestamp;
                HealthComponent asteroidHealth = Mappers.health.get(otherBody);
                if (shield.state == ShieldComponent.State.supercharged && !shield.smashBreak && asteroidHealth != null) {
                    //supercharged ram: charge spent shattering the asteroid, shield breaks with it
                    //break deferred to ShieldSystem, cannot destroy fixture or vent while physics is locked
                    float bashDamage = asteroidHealth.maxHealth * shield.bashDamageMultiplier;
                    Gdx.app.debug(getClass().getSimpleName(), "supercharged shield bash: " + bashDamage + " to [" + DebugUtil.objString(otherBody) + "]");
                    damage(engine, otherBody, entity, bashDamage, contact, Mappers.physics.get(otherBody).body);
                    shield.smashBreak = true;
                } else {
                    //one time use blast: stored heat burns into the first asteroid struck, then must be recharged
                    float storedHeat = shield.heat + shield.overHeat;
                    if (storedHeat > 0) {
                        float blastDamage = storedHeat * shield.blastDamage;
                        shield.heat = 0;
                        shield.overHeat = 0;
                        Gdx.app.debug(getClass().getSimpleName(), "shield blast heat dump: " + blastDamage + " to [" + DebugUtil.objString(otherBody) + "]");
                        damage(engine, otherBody, entity, blastDamage, contact, Mappers.physics.get(otherBody).body);
                    }
                    if (impulse > vehicleDamageThreshold) {
                        //"Shield Bash": bonus damage relative to size of asteroid and how hard impact impulse was
                        //float shieldDamage = (impulse * shield.impactMultiplier);
                        //float shieldDamage = (impulse * shield.impactMultiplier) * asteroid.area;
                        float shieldDamage = (impulse * impactMultiplier) * asteroid.area;
                        shieldDamage *= shield.impactMultiplier;
                        Gdx.app.debug(getClass().getSimpleName(), "shield impact damage: " + shieldDamage + " to [" + DebugUtil.objString(otherBody) + "]");
                        damage(engine, otherBody, entity, shieldDamage, contact, Mappers.physics.get(otherBody).body);
                    }
                }
            }
            return; //protected by shield
        }
        
        //impact sound light and hull scrape
        if (impulse < vehicleDamageThreshold) {
            if (impulse > 1) {
                sound.hullImpactLight(impulse / vehicleDamageThreshold);
            } else {
                //todo: scrapping dragging hull across asteroid
                //float friction = contact.getFriction();
                //float tangent = contact.getTangentSpeed();
            }
            return;
        }
        
        //do damage
        Gdx.app.debug(getClass().getSimpleName(), "high impact damage: " + relativeDamage + " to [" + DebugUtil.objString(entity) + "]");
        damage(engine, entity, otherBody, relativeDamage, contact, body);

        //damaged entity was controlled by player, vibrate on impact
        if (Mappers.controlFocus.get(entity) != null) {
            //warning: system coupling
            engine.getSystem(ControllerInputSystem.class).vibrate(150, 1f);
            engine.getSystem(CameraSystem.class).impact(entity);
            sound.hullImpactHeavy(1);
        }
    }
    //endregion

    public static HealthComponent damage(Engine engine, Entity entity, Entity source, float damage, Contact contact, Body damagedBody) {
        WorldManifold manifold = contact.getWorldManifold();
        //we only need the first point in this case
        Vector2 p1 = manifold.getPoints()[0];
        return damage(engine, entity, source, damage, p1, damagedBody);
    }

    public static HealthComponent damage(Engine engine, Entity entity, Entity source, float damage, Vector2 location, Body damagedBody) {
        return damage(engine, entity, source, damage, location, damagedBody, true);
    }

    private static HealthComponent damage(Engine engine, Entity entity, Entity source, float damage, Vector2 location, Body damagedBody, boolean allowDamagePropagation) {
        if (damage <= 0) return null;
        //Gdx.app.debug("", "damage: " + damage + " - from: " + DebugUtil.objString(source) + " to: " + DebugUtil.objString(entity));
        
        HealthComponent health = Mappers.health.get(entity);
        if (health == null) return null;
        
        if (health.health <= 0) {
            if (Mappers.remove.get(entity) == null) {
                Gdx.app.error(Box2DContactListener.class.getSimpleName(), "damage to [" + DebugUtil.objString(entity) + "] ignored. ENTITY NOT MARKED FOR REMOVAL!");
            }
            return null;
        }
        
        PassiveShieldComponent passiveShield = Mappers.passiveShield.get(entity);
        if (passiveShield != null && passiveShield.shield >= 0) {
            passiveShield.shield = MathUtils.clamp(passiveShield.shield, 0, passiveShield.maxShield);//safety clamp for sanity
            float remainingDamage = damage - passiveShield.shield;
            //Gdx.app.debug("", "shield: " + passiveShield.shield + ", damage: " + damage + ", remain:" + remainingDamage);
            passiveShield.shield -= damage;
            long timestamp = GameScreen.getGameTimeCurrent();
            passiveShield.lastHit = timestamp;
            if (passiveShield.shield <= 0) {
                //break passive shield
                passiveShield.shield = 0;
                passiveShield.lastBroken = timestamp;
                //todo: passive shield break sound
                Gdx.app.debug("", "shield broken");
            }
            
            //pass on any remaining damage after shield has absorbed
            damage = remainingDamage;
            
            if (damage <= 0) return null;
        }

        StatsComponent stats = Mappers.stat.get(entity);
        if (stats != null) {
            stats.damageTaken += damage;
        }
        StatsComponent sourceStats = Mappers.stat.get(source);
        if (sourceStats != null) {
            sourceStats.shotsHit++;
            sourceStats.damageDealt += damage;
        }

        health.lastHitTime = GameScreen.getGameTimeCurrent();
        health.lastHitSource = source;
        health.health -= damage;
        boolean destroyed = false;
        if (health.health <= 0) {
            if (SpaceProject.configManager.getConfig(DebugConfig.class).invincible && Mappers.controlFocus.get(entity) != null) {
                health.health = health.maxHealth; //debug hack!!!!!
                Gdx.app.log(Box2DContactListener.class.getSimpleName(),"saved your life");
            } else {
                destroyed = true;
                //damage propagation: remaining damage past zero is split among child shards
                float damagePropagation = 0;
                if (allowDamagePropagation && SpaceProject.configManager.getConfig(DebugConfig.class).damagePropagation) {
                    damagePropagation = -health.health;
                }
                destroy(engine, entity, source, damagedBody, damagePropagation);
            }
        } else {
            if (health.health / health.maxHealth < 0.25f && Mappers.controlFocus.get(entity) != null) {
                engine.getSystem(SoundSystem.class).healthAlarm(Mappers.sound.get(entity));
            }
        }

        CannonComponent cannon = Mappers.cannon.get(source);
        if (cannon != null) {
            cannon.lastHitTime = GameScreen.getGameTimeCurrent();//hit marker!
            //goal: reward player for accuracy -> hits on reduce heat
            //cannon upgrades?: level 1,2,3 eg:
            // level 1 is basic starter cannon
            // level 2 increases damage and firerate
            // level 3 adds cooldown reduction on hit?
            //cannon.heat -= 0.05f;
            //if (cannon.heat < 0) cannon.heat = 0;
        }

        HUDSystem.damageMarker(location, damage, destroyed);
        return health;
    }
    
    private static void destroy(Engine engine, Entity entity, Entity source, Body damagedBody, float damagePropagation) {
        entity.add(new RemoveComponent());

        AsteroidComponent asteroid = Mappers.asteroid.get(entity);
        if (asteroid != null) {
            //NOTE: cannot CreateBody() during physics step
            engine.getSystem(AsteroidBeltSystem.class).destroyAsteroid(asteroid,
                damagedBody.getPosition().cpy(), damagedBody.getLinearVelocity().cpy(),
                damagedBody.getAngle(), damagedBody.getAngularVelocity(), damagePropagation, source);
            return;
        }

        if (Mappers.controlFocus.get(entity) != null) {
            engine.getSystem(ControllerInputSystem.class).vibrate(150, 1f);
            //create respawn entity for player
            respawnPlayer(engine, entity, source);
        }

        VehicleComponent vehicle = Mappers.vehicle.get(entity);
        if (vehicle != null) {
            //if entity was part of a cluster, remove all entities attached to cluster
            Array<Entity> cluster = ECSUtil.getAttachedEntities(engine, entity);
            for (Entity e : cluster) {
                e.add(new RemoveComponent());
            }
            /*
            //drop inventory
            CargoComponent cargoComponent = Mappers.cargo.get(entity);
            if (cargoComponent != null) {
                int items = cargoComponent.count;
                for (int i = 0; i <= items; i++) {
                    Color color = new Color(MathUtils.random(), MathUtils.random(), MathUtils.random(), 1);
                    EntityBuilder.dropResource(damagedBody.getPosition(), damagedBody.getLinearVelocity(), color);
                }
            }*/
            
            //shatter asteroid that was hit
            AsteroidComponent sourceAsteroid = Mappers.asteroid.get(source);
            if (sourceAsteroid != null /*&& Mappers.remove.get(source) == null*/) {
                PhysicsComponent physics = Mappers.physics.get(source);
                //NOTE: damage propagation disabled here: 10000 damage would cascade through every shard generation
                damage(engine, source, entity, 10000, damagedBody.getPosition(), physics.body, false);
            }
            //radial blast: push nearby bodies (asteroid shards, asteroids, ships) outward from explosion
            engine.getSystem(ExplosionSystem.class).queueBlast(damagedBody.getPosition());
            //visual: expanding blast ring (player death already gets its own red ring in respawnPlayer)
            if (Mappers.controlFocus.get(entity) == null) {
                ProjectileHitRenderSystem.hit(damagedBody.getPosition().x, damagedBody.getPosition().y, Color.ORANGE);
            }
            
            Gdx.app.log(Box2DContactListener.class.getSimpleName(), "[" + DebugUtil.objString(entity) + "] destroyed by: [" + DebugUtil.objString(source) + "]");
            engine.getSystem(SoundSystem.class).shipExplode();
        }
    }

    /** creates a temporary death marker entity to mark the position of death.
     *  sets animation timer
     *  handles some special cases are transferring trail to continue rendering once player entity is removed from engine.
     *  respawn handled by {@link PlayerSpawnSystem}
     */
    private static void respawnPlayer(Engine engine, Entity entity, Entity source) {
        Entity respawnEntity = new Entity();

        ECSUtil.transferComponent(entity, respawnEntity, TrailComponent.class);

        StatsComponent stats = (StatsComponent) ECSUtil.transferComponent(entity, respawnEntity, StatsComponent.class);
        if (stats != null) {
            stats.deaths++;
            CargoComponent cargo = Mappers.cargo.get(entity);
            if (cargo != null) {
                int totalLost = 0;
                for (int i : cargo.inventory.values()) {
                    totalLost += i;
                }
                stats.resourcesLost += totalLost;
            }
        } else{
            Gdx.app.debug(Box2DContactListener.class.getSimpleName(), "warning! no stats on player?");
        }

        //set to position of player death
        TransformComponent transform = new TransformComponent();
        transform.pos.set(Mappers.transform.get(entity).pos);
        respawnEntity.add(transform);
        //set camera focus to temporary respawn object
        respawnEntity.add(new CameraFocusComponent());

        RespawnComponent respawn = new RespawnComponent();
        respawn.saveCredits = Mappers.cargo.get(entity).credits;//hack!
        respawn.spawn = RespawnComponent.AnimState.pause;
        respawn.timeout = new SimpleTimer(3000, true);
        respawn.reason = "any key to respawn";
        if (Mappers.star.get(source) != null) {
            respawn.reason = "stars are hot";
        } else if (Mappers.asteroid.get(source) != null) {
            String input = Input.Keys.toString(SpaceProject.configManager.getConfig(KeyConfig.class).activateShield);
            if (engine.getSystem(DesktopInputSystem.class).getControllerHasFocus()) {
                input = "l-trigger";
            }
            if (Mappers.shield.get(entity) != null) {
                respawn.reason = "hold [" + input.toUpperCase() + "] to activate shield";
            }
        }
        respawnEntity.add(respawn);

        engine.addEntity(respawnEntity);
        //explode particle fx at death location (separate short-lived entity)
        //spawnExplosion(engine, transform.pos);
        //outward ring effect
        ProjectileHitRenderSystem.hit(transform.pos.x, transform.pos.y, Color.RED);
        Gdx.app.debug(Box2DContactListener.class.getSimpleName(), "create respawn(" + respawn.reason + ") marker: " + DebugUtil.objString(respawnEntity) + " for " + DebugUtil.objString(entity));
        
        //freeze frame on death (debug toggle), otherwise keep clearing normally
        DebugConfig debugCFG = SpaceProject.configManager.getConfig(DebugConfig.class);
        if (debugCFG.deathFreezeScreen) {
            engine.getSystem(ClearScreenSystem.class).setProcessing(false);
        }
        //engine.getSystem(SpaceParallaxSystem.class).setProcessing(false);
    }

    /** creates a short-lived entity that plays a one-shot explosion particle burst at the given position.
     *  self-removes via {@link ExpireComponent} once the burst has finished. */
    private static void spawnExplosion(Engine engine, Vector2 pos) {
        Entity explosionEntity = new Entity();

        TransformComponent transform = new TransformComponent();
        transform.pos.set(pos);
        explosionEntity.add(transform);

        ParticleComponent particle = new ParticleComponent();
        particle.type = ParticleComponent.EffectType.shipExplode;
        particle.offset = new Vector2();
        particle.angle = 0;
        explosionEntity.add(particle);

        //self-destroy after the burst has finished playing
        ExpireComponent expire = new ExpireComponent();
        expire.timer = new SimpleTimer(2000, true);
        explosionEntity.add(expire);

        engine.addEntity(explosionEntity);
    }

}
