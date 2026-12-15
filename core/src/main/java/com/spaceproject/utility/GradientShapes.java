package com.spaceproject.utility;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import space.earlygrey.shapedrawer.ShapeDrawer;

/**
 * Filled shapes with smooth gradients, built as triangle strips with per-vertex alpha.
 * Requires a ShapeDrawer backed by a PolygonSpriteBatch.
 */
public class GradientShapes {

    //scratch colors, overwritten by each call; rendering is single threaded
    private static final Color solidColor = new Color();
    private static final Color edgeColorA = new Color();
    private static final Color edgeColorB = new Color();

    /**
     * Draws a ring-shaped band that peaks at midAlpha at midRadius and fades to fully transparent
     * at both the inner and outer band edges.
     *
     * @param segments number of angular subdivisions around the ring
     */
    public static void fadedRing(ShapeDrawer shape, float centerX, float centerY,
                                 float innerRadius, float midRadius, float outerRadius,
                                 int segments, Color color, float midAlpha) {
        solidColor.set(color);
        solidColor.a = midAlpha;
        fadedRing(shape, centerX, centerY, innerRadius, midRadius, outerRadius, segments,
                solidColor, solidColor);
    }

    /**
     * Draws a ring-shaped band whose inner and outer halves peak at midRadius in the given colors
     * (alpha included) and fade to fully transparent at the band edges. Pass the same color for
     * both sides for a uniform centerline.
     *
     * @param segments number of angular subdivisions around the ring
     */
    public static void fadedRing(ShapeDrawer shape, float centerX, float centerY,
                                 float innerRadius, float midRadius, float outerRadius,
                                 int segments, Color innerColor, Color outerColor) {
        //hue-matched transparent edges, so the fade keeps its color all the way to invisible
        edgeColorA.set(innerColor);
        edgeColorA.a = 0;
        edgeColorB.set(outerColor);
        edgeColorB.a = 0;
        fadedRing(shape, centerX, centerY, innerRadius, midRadius, outerRadius, segments,
                innerColor, outerColor, edgeColorA, edgeColorB);
    }

    /**
     * Draws a ring-shaped band that fades from the edge colors (including their alpha) at the inner
     * and outer radii up to peak colors at midRadius. The inner and outer halves of the band get
     * separate peak colors, both painted at the same centerline radius, so each side of the ring can
     * carry its own brightest hue. Pass the same color for both peaks for a uniform centerline.
     *
     * @param segments number of angular subdivisions around the ring
     */
    public static void fadedRing(ShapeDrawer shape, float centerX, float centerY,
                                 float innerRadius, float midRadius, float outerRadius,
                                 int segments, Color innerPeakColor, Color outerPeakColor,
                                 Color innerEdgeColor, Color outerEdgeColor) {

        for (int i = 0; i < segments; i++) {
            float angleA = MathUtils.PI2 * i / segments;
            float angleB = MathUtils.PI2 * (i + 1) / segments;
            float cosA = MathUtils.cos(angleA);
            float sinA = MathUtils.sin(angleA);
            float cosB = MathUtils.cos(angleB);
            float sinB = MathUtils.sin(angleB);

            float innerAx = centerX + cosA * innerRadius;
            float innerAy = centerY + sinA * innerRadius;
            float innerBx = centerX + cosB * innerRadius;
            float innerBy = centerY + sinB * innerRadius;
            float midAx = centerX + cosA * midRadius;
            float midAy = centerY + sinA * midRadius;
            float midBx = centerX + cosB * midRadius;
            float midBy = centerY + sinB * midRadius;
            float outerAx = centerX + cosA * outerRadius;
            float outerAy = centerY + sinA * outerRadius;
            float outerBx = centerX + cosB * outerRadius;
            float outerBy = centerY + sinB * outerRadius;

            //inner quad: edge color at the inner radius, inner peak color at the ring centerline
            shape.filledTriangle(innerAx, innerAy, innerBx, innerBy, midBx, midBy, innerEdgeColor, innerEdgeColor, innerPeakColor);
            shape.filledTriangle(innerAx, innerAy, midBx, midBy, midAx, midAy, innerEdgeColor, innerPeakColor, innerPeakColor);
            //outer quad: outer peak color at the ring centerline, edge color at the outer radius
            shape.filledTriangle(midAx, midAy, midBx, midBy, outerBx, outerBy, outerPeakColor, outerPeakColor, outerEdgeColor);
            shape.filledTriangle(midAx, midAy, outerBx, outerBy, outerAx, outerAy, outerPeakColor, outerEdgeColor, outerEdgeColor);
        }
    }

    /**
     * Strokes the triangle-strip skeleton of a ring: the three radial chords, the radial edges, and
     * the quad diagonals matching the triangle cuts used by {@link #fadedRing}. For visualizing geometry.
     */
    public static void ringWireframe(ShapeRenderer line, float centerX, float centerY,
                                     float innerRadius, float midRadius, float outerRadius, int segments) {
        for (int i = 0; i < segments; i++) {
            float angleA = MathUtils.PI2 * i / segments;
            float angleB = MathUtils.PI2 * (i + 1) / segments;
            float cosA = MathUtils.cos(angleA);
            float sinA = MathUtils.sin(angleA);
            float cosB = MathUtils.cos(angleB);
            float sinB = MathUtils.sin(angleB);

            float innerAx = centerX + cosA * innerRadius;
            float innerAy = centerY + sinA * innerRadius;
            float innerBx = centerX + cosB * innerRadius;
            float innerBy = centerY + sinB * innerRadius;
            float midAx = centerX + cosA * midRadius;
            float midAy = centerY + sinA * midRadius;
            float midBx = centerX + cosB * midRadius;
            float midBy = centerY + sinB * midRadius;
            float outerAx = centerX + cosA * outerRadius;
            float outerAy = centerY + sinA * outerRadius;
            float outerBx = centerX + cosB * outerRadius;
            float outerBy = centerY + sinB * outerRadius;

            line.line(innerAx, innerAy, innerBx, innerBy);
            line.line(midAx, midAy, midBx, midBy);
            line.line(outerAx, outerAy, outerBx, outerBy);
            line.line(innerAx, innerAy, midAx, midAy);
            line.line(midAx, midAy, outerAx, outerAy);
            //diagonals, same cuts as fadedRing's triangle pairs
            line.line(innerAx, innerAy, midBx, midBy);
            line.line(midAx, midAy, outerBx, outerBy);
        }
    }
}
