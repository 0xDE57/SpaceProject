package com.spaceproject.systems;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;
import com.spaceproject.SpaceProject;
import com.spaceproject.components.AsteroidBeltComponent;
import com.spaceproject.components.TransformComponent;
import com.spaceproject.config.DebugConfig;
import com.spaceproject.utility.GradientShapes;
import com.spaceproject.utility.Mappers;
import space.earlygrey.shapedrawer.ShapeDrawer;

import static com.spaceproject.screens.MyScreenAdapter.cam;

/**
 * Renders asteroid belts (stellar disks) as a gradient-filled ring, peaking on the orbit path
 * and fading to transparent at both band edges. 
 */
public class AsteroidBeltRenderSystem extends EntitySystem implements Disposable {

    private static final DebugConfig debugCFG = SpaceProject.configManager.getConfig(DebugConfig.class);

    private final int beltSegments = 96;
    private final float beltWidthScale = 1.5f;
    //grid-dust gray, alpha is the peak opacity at the orbit path centerline
    private final Color beltColor = new Color(0.51f, 0.5f, 0.5f, 0.3f);
    
    //debug mode: each gradient stop a distinct hue to see which param paints where
    private final Color rainbowInnerEdge = Color.RED.cpy();    //painted at midRadius - halfBand
    private final Color rainbowInnerPeak = Color.GREEN.cpy();  //painted at midRadius, inner side of the centerline
    private final Color rainbowOuterPeak = Color.CYAN.cpy();   //painted at midRadius, outer side of the centerline
    private final Color rainbowOuterEdge = Color.BLUE.cpy();   //painted at midRadius + halfBand

    private final PolygonSpriteBatch batch;
    private final Texture texture;
    private final ShapeDrawer shape;
    private final ShapeRenderer line = new ShapeRenderer();

    private ImmutableArray<Entity> belts;

    public AsteroidBeltRenderSystem() {
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGB888);
        pixmap.setColor(Color.WHITE);
        pixmap.drawPixel(0, 0);
        texture = new Texture(pixmap);
        pixmap.dispose();
        TextureRegion region = new TextureRegion(texture, 0, 0, 1, 1);
        batch = new PolygonSpriteBatch();
        shape = new ShapeDrawer(batch, region);
    }

    @Override
    public void addedToEngine(Engine engine) {
        belts = engine.getEntitiesFor(Family.all(AsteroidBeltComponent.class, TransformComponent.class).get());
    }

    @Override
    public void update(float deltaTime) {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        batch.setProjectionMatrix(cam.combined);
        batch.begin();
        for (Entity entity : belts) {
            AsteroidBeltComponent belt = Mappers.asteroidBelt.get(entity);
            Vector2 pos = Mappers.transform.get(entity).pos;
            float halfBand = belt.bandWidth * 0.5f * beltWidthScale;
            if (debugCFG.beltRainbowColors) {
                GradientShapes.fadedRing(shape, pos.x, pos.y,
                        belt.radius - halfBand, belt.radius,
                        belt.radius + halfBand, beltSegments,
                        rainbowInnerPeak, rainbowOuterPeak, rainbowInnerEdge, rainbowOuterEdge);
            }
            else {
                GradientShapes.fadedRing(shape, pos.x, pos.y,
                        belt.radius - halfBand, belt.radius,
                        belt.radius + halfBand, beltSegments, beltColor, beltColor);
            }
        }
        batch.end();

        if (debugCFG.drawBeltOutlines || debugCFG.drawBeltTriangles) {
            line.setProjectionMatrix(cam.combined);
            line.begin(ShapeRenderer.ShapeType.Line);
            for (Entity entity : belts) {
                AsteroidBeltComponent belt = Mappers.asteroidBelt.get(entity);
                Vector2 pos = Mappers.transform.get(entity).pos;
                float halfBand = belt.bandWidth * 0.5f * beltWidthScale;
                if (debugCFG.drawBeltOutlines) {
                    line.setColor(Color.YELLOW);
                    line.circle(pos.x, pos.y, belt.radius - (belt.bandWidth / 2));
                    line.circle(pos.x, pos.y, belt.radius + (belt.bandWidth / 2));
                }
                if (debugCFG.drawBeltTriangles) {
                    //magenta wireframe shows the triangle-strip geometry and where each color stop lands
                    line.setColor(Color.MAGENTA);
                    GradientShapes.ringWireframe(line, pos.x, pos.y,
                            belt.radius - halfBand, belt.radius, belt.radius + halfBand, beltSegments);
                }
            }
            line.end();
        }

        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    @Override
    public void dispose() {
        batch.dispose();
        texture.dispose();
        line.dispose();
    }
}
