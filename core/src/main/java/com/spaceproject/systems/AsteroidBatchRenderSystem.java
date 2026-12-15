package com.spaceproject.systems;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.*;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.DefaultPool;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.Pool;
import com.spaceproject.components.AsteroidComponent;
import com.spaceproject.components.HealthComponent;
import com.spaceproject.components.ItemComponent;
import com.spaceproject.components.TransformComponent;
import com.spaceproject.math.InsetPolygonCache;
import com.spaceproject.screens.GameScreen;
import com.spaceproject.utility.Mappers;
import space.earlygrey.shapedrawer.JoinType;
import space.earlygrey.shapedrawer.ShapeDrawer;

public class AsteroidBatchRenderSystem extends IteratingSystem implements Disposable {
    
    boolean debugRevealAll = false;
    
    final ShapeDrawer shapeDrawer;
    final Batch batch;
    final Texture texture;
    final InsetPolygonCache polygonCache;
    final Color tempColor;
    final Color defaultOutline;
    
    float lineWidth = 0.18f;
    float borderGrowMultiplier = 0.75f;
    JoinType joinType = JoinType.POINTY;
    
    boolean asteroidAutoLOD = true;
    boolean fpsLimitedLOD = true;
    
    public enum PathMode {
        CENTERED, //current default
        INSET,
        OUTSET
    }
    
    PathMode mode = PathMode.INSET;
    
    boolean debugRenderTriangleQuality = false;
    
    //ghost polygons: when an asteroid is destroyed, its shape lingers as a ghost that shrinks and fades out
    static class Ghost implements Pool.Poolable {
        float[] localVerts; //polygon vertices relative to centroid (reused across pool cycles)
        float[] drawVerts; //scratch buffer, transformed verts sent to shape drawer (reused across pool cycles)
        int count;
        float cx, cy; //centroid world position
        float velX, velY; //drift with the destroyed asteroid's momentum
        float angle; //degrees
        float angularVel; //degrees per second
        float red, green, blue;
        float life;
        
        void init(AsteroidComponent asteroid, Vector2 pos, Vector2 vel, float parentAngle, float parentAngularVel, Vector2 centroid) {
            float[] src = asteroid.polygon.getVertices();
            count = src.length;
            if (localVerts == null || localVerts.length < count) {
                localVerts = new float[count];
                drawVerts = new float[count];
            }
            //copy verts relative to centroid so the ghost can scale about its center
            GeometryUtils.polygonCentroid(src, 0, count, centroid);
            for (int i = 0; i < count; i += 2) {
                localVerts[i] = src[i] - centroid.x;
                localVerts[i + 1] = src[i + 1] - centroid.y;
            }
            cx = centroid.rotateRad(parentAngle).x + pos.x;
            cy = centroid.y + pos.y;
            velX = vel.x;
            velY = vel.y;
            angle = parentAngle * MathUtils.radiansToDegrees;
            angularVel = parentAngularVel * MathUtils.radiansToDegrees;
            red = asteroid.color.r;
            green = asteroid.color.g;
            blue = asteroid.color.b;
            life = GHOST_LIFE;
        }
        
        @Override
        public void reset() {
            //all primitives except owned buffers, nothing to release
            // https://libgdx.com/wiki/articles/memory-management#object-pooling
        }
    }
    
    static final float GHOST_LIFE = 0.25f;
    static final float GHOST_GROWTH = -1f;
    static final int GHOST_MAX = 100;
    
    final Array<Ghost> ghosts = new Array<>(false, 64);
    final Pool<Ghost> ghostPool = new DefaultPool<>(Ghost::new, 4, GHOST_MAX);
    final Vector2 ghostCentroid = new Vector2();
    
    public AsteroidBatchRenderSystem() {
        super(Family.all(AsteroidComponent.class, TransformComponent.class).get());
        
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGB888);
        pixmap.setColor(Color.WHITE);
        pixmap.drawPixel(0, 0);
        texture = new Texture(pixmap);
        pixmap.dispose();
        TextureRegion region = new TextureRegion(texture, 0, 0, 1, 1);
        batch = new PolygonSpriteBatch();
        shapeDrawer = new ShapeDrawer(batch, region);
        polygonCache = new InsetPolygonCache(8);
        
        tempColor = new Color();
        defaultOutline = new Color(0.5f, 0.5f, 0.5f, 1);
    }
    
    @Override
    public void update(float deltaTime) {
        batch.setProjectionMatrix(GameScreen.cam.combined);
        
        //todo: not all asteroids need transparency, only glass. could potentially sort enable blending for only glassteroids? profiler.
        //enable transparency
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        
        batch.begin();
        renderGhosts(deltaTime); //under the asteroids
        super.update(deltaTime);
        batch.end();
        
        Gdx.gl.glDisable(GL20.GL_BLEND);
        
        if (GameScreen.isDebugMode) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.J)) {
                switch (joinType) {
                    case NONE:
                        joinType = JoinType.POINTY;
                        break;
                    case POINTY:
                        joinType = JoinType.SMOOTH;
                        break;
                    case SMOOTH:
                        joinType = JoinType.NONE;
                        break;
                }
                Gdx.app.debug(getClass().getSimpleName(), "JoinType: " + joinType);
            }
            if (Gdx.input.isKeyJustPressed(Input.Keys.K)) {
                switch (mode) {
                    case CENTERED:
                        mode = PathMode.INSET;
                        break;
                    case INSET:
                        mode = PathMode.OUTSET;
                        break;
                    case OUTSET:
                        mode = PathMode.CENTERED;
                        break;
                }
                Gdx.app.debug(getClass().getSimpleName(), "Outline Mode: " + mode);
            }
            if (Gdx.input.isKeyPressed(Input.Keys.NUMPAD_ADD)) {
                lineWidth += 2f * deltaTime;
            }
            if (Gdx.input.isKeyPressed(Input.Keys.NUMPAD_SUBTRACT)) {
                lineWidth -= 2f * deltaTime;
            }
        }
    }
    
    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        AsteroidComponent asteroid = Mappers.asteroid.get(entity);
        TransformComponent transform = Mappers.transform.get(entity);
        
        //set polygon translation and rotation
        Polygon polygon = asteroid.polygon;
        polygon.setRotation(transform.rotation * MathUtils.radiansToDegrees);
        polygon.setPosition(transform.pos.x, transform.pos.y);
        
        //set color based on type and health
        HealthComponent health = Mappers.health.get(entity);
        float ratio = health.health / health.maxHealth;
        long timeSinceDmg = GameScreen.getGameTimeCurrent() - health.lastHitTime;
        long hitTime = 10;
        if (timeSinceDmg < hitTime) {
            float fade = (float) timeSinceDmg / hitTime;
            ratio -= fade * 0.125f;
        }
        if (asteroid.composition == ItemComponent.Resource.GLASS) {
            tempColor.set(asteroid.color);
        } else {
            //tempColor.set(Color.BLACK).lerp(asteroid.revealed ? asteroid.color : defaultOutline, 1 - ratio);
            tempColor.set(Color.BLACK).lerp(asteroid.color, 1 - ratio);
        }
        hitTime = 500;
        long timeSinceHit = GameScreen.getGameTimeCurrent() - asteroid.lastShieldHit;
        if (timeSinceHit < hitTime) {
            float fade = (float) timeSinceHit / hitTime;
            tempColor.lerp(asteroid.color, 1 - fade);
        }
        /* determine orbit lock
        if (asteroid.parentOrbitBody == null) {
            color.set(1-ratio, 0 ,0, 1);//black to red
        } else {
            color.set(1, ratio, ratio, 1);//white to red
        }*/
        shapeDrawer.setColor(tempColor);
        shapeDrawer.filledPolygon(polygon);
        
        //mesh outline
        tempColor.set(defaultOutline);
        float tempWidth = lineWidth;
        if (timeSinceDmg < hitTime) {
            float fade = (float) timeSinceDmg / hitTime;
            tempColor.lerp(asteroid.color, 1 - fade);
            //float rnd = MathUtils.random(-1f, 1f) * 0.5f * borderGrowMultiplier;
            tempWidth += (tempWidth * borderGrowMultiplier) * (1 - fade);// + rnd;
        }
        if (asteroid.revealed || debugRevealAll) {
            tempColor.set(asteroid.color);
        }
        tempColor.a = 1;
        shapeDrawer.setColor(tempColor);
        
        PathMode tempMode = mode;
        JoinType tempjoin = joinType;
        if (asteroidAutoLOD) {
            //LOD - auto adjust rendering quality
            //  JoinType: POINTY and SMOOTH are more expensive than NONE
            //  PathMode: INSET and OUTSET are more expensive than CENTERED
            //  1. reduce asteroid render cost when zoomed out far enough
            //  2. reduce render cost when fps is detected to be below threshold
            if (GameScreen.cam.zoom > 15f || fpsLimitedLOD) {
                tempMode = PathMode.CENTERED;
                tempjoin = JoinType.NONE;
            }
            int frames = Gdx.graphics.getFramesPerSecond();
            if (fpsLimitedLOD) {
                if (frames > 45) {
                    fpsLimitedLOD = false;
                    Gdx.app.debug(getClass().getSimpleName(), "Asteroid LOD restored due to frames: " + frames);
                }
            } else {
                if (frames < 30) {
                    fpsLimitedLOD = true;
                    Gdx.app.debug(getClass().getSimpleName(), "Asteroid LOD dropped asteroid quality due to low frames: " + frames);
                }
            }
        }
        
        
        //NOTE: ConvexHull by default produces CCW.
        // Does DelaunayTriangulator produces CW? Child triangles seem flipped?
        // attempt to detect winding; isCCW not seem to work even when ensure... bug?
        boolean ccw = polygon.getVertices().length > 6;//GeometryUtils.isCCW(vertices, 0 , vertices.length);
        switch (tempMode) {
            case CENTERED:
                shapeDrawer.polygon(polygon, lineWidth, tempjoin);
                break;
            case INSET:
                float[] innerPoly = polygonCache.insetPolygon(polygon.getTransformedVertices(), tempWidth * 0.5f, ccw);
                shapeDrawer.polygon(innerPoly, 0, polygon.getVertices().length, tempWidth, tempjoin);
                break;
            case OUTSET:
                float[] outerPoly = polygonCache.insetPolygon(polygon.getTransformedVertices(), tempWidth * 0.5f, !ccw);
                shapeDrawer.polygon(outerPoly, 0, polygon.getVertices().length, tempWidth, tempjoin);
                break;
        }
        
        /*
        EarClippingTriangulator ear = new EarClippingTriangulator();
        ShortArray arrRes = ear.computeTriangles(polygon.getTransformedVertices());
        shapeDrawer.setColor(1, 1, 1, 1);
        shapeDrawer.triangles(polygon.getTransformedVertices(), arrRes.items, 0, 0);*/
        
        /*
        //hit ring animation test...
        if (asteroidAutoLOD && !fpsLimitedLOD) {
            if (GameScreen.cam.zoom < 10f && tempMode == PathMode.INSET) {
                if (timeSinceDmg < hitTime) {
                    float fade = (float) timeSinceDmg / hitTime;
                    float outlineWidth = lineWidth * fade;
                    float[] outerPoly = polygonCache.insetPolygon(polygon.getTransformedVertices(), outlineWidth * 0.5f, !ccw);
                    
                    tempColor.a = fade;
                    shapeDrawer.setColor(tempColor);
                    shapeDrawer.polygon(outerPoly, 0, polygon.getVertices().length, outlineWidth, tempjoin);
               }
            }
        }*/
        
        if (debugRenderTriangleQuality && polygon.getVertices().length == 6) {
            float[] verts = polygon.getVertices();
            float quality = GeometryUtils.triangleQuality(
                verts[0], verts[1],
                verts[2], verts[3],
                verts[4], verts[5]);
            tempColor.set(quality, quality, quality, 1);
            shapeDrawer.setColor(tempColor);
            shapeDrawer.filledPolygon(polygon);
            shapeDrawer.setColor(asteroid.color);
            shapeDrawer.polygon(polygon, lineWidth, JoinType.NONE);
        }
    }
    
    public void addGhost(AsteroidComponent asteroid, Vector2 pos, Vector2 vel, float angle, float angularVelocity) {
        if (ghosts.size >= GHOST_MAX) {
            ghostPool.free(ghosts.removeIndex(0));//remove oldest ghost
        }
        Ghost ghost = ghostPool.obtain();
        ghost.init(asteroid, pos, vel, angle, angularVelocity, ghostCentroid);
        ghosts.add(ghost);
    }
    
    private void renderGhosts(float deltaTime) {
        for (int i = ghosts.size - 1; i >= 0; i--) {
            Ghost ghost = ghosts.get(i);
            ghost.life -= deltaTime;
            
            float progress = 1 - ghost.life / GHOST_LIFE;
            float scale = 1 + GHOST_GROWTH * progress;
            if (scale <= 0) {
                ghosts.removeIndex(i);
                ghostPool.free(ghost);
                continue;
            }
            //drift with momentum of the destroyed asteroid
            ghost.cx += ghost.velX * deltaTime;
            ghost.cy += ghost.velY * deltaTime;
            ghost.angle += ghost.angularVel * deltaTime;
            
            float radians = ghost.angle * MathUtils.degreesToRadians;
            float cos = (float)Math.cos(radians) * scale;
            float sin = (float)Math.sin(radians) * scale;
            for (int v = 0; v < ghost.count; v += 2) {
                float x = ghost.localVerts[v];
                float y = ghost.localVerts[v + 1];
                ghost.drawVerts[v] = x * cos - y * sin + ghost.cx;
                ghost.drawVerts[v + 1] = x * sin + y * cos + ghost.cy;
            }
            
            tempColor.set(ghost.red, ghost.green, ghost.blue, MathUtils.clamp(scale, 0, 1));
            shapeDrawer.setColor(tempColor);
            shapeDrawer.filledPolygon(ghost.drawVerts, 0, ghost.count);
        }
    }
    
    @Override
    public void dispose() {
        batch.dispose();
    }
    
}
