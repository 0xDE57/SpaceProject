package com.spaceproject.utility;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;

/**
 * Stroked shapes with dashed outlines, drawn as short line chords so they work in
 * ShapeRenderer.ShapeType.Line mode. Advancing the phase over time animates the dashes
 * along the path, i.e. a marching ants effect.
 */
public class DottedShapes {

    //max angular size of a single chord, in radians, so dashes hug the curve instead of bulging as straight chords
    private static final float maxChordRadians = 5f * MathUtils.degreesToRadians;

    /**
     * Draws a straight line as evenly spaced dashes.
     *
     * @param segmentCount number of dash+gap periods along the line
     * @param dashRatio    fraction of each period covered by a dash, 0..1
     * @param phaseLength  shifts the dash pattern along the line in world units, 0 for a static
     *                     dashed line; animate this for marching ants
     */
    public static void dottedLine(ShapeRenderer shape, float x1, float y1, float x2, float y2, int segmentCount, float dashRatio, float phaseLength) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0 || segmentCount <= 0) {
            return;
        }
        float unitX = dx / length;
        float unitY = dy / length;
        float period = length / segmentCount;
        float dashLength = period * dashRatio;

        //wrap phase into one period and start one period early so dashes entering the line start are visible
        float phase = phaseLength % period;
        for (float traveled = phase - period; traveled < length; traveled += period) {
            float dashStart = Math.max(traveled, 0);
            float dashEnd = Math.min(traveled + dashLength, length);
            if (dashEnd > dashStart) {
                shape.line(x1 + unitX * dashStart, y1 + unitY * dashStart,
                        x1 + unitX * dashEnd, y1 + unitY * dashEnd);
            }
        }
    }

    /**
     * Draws a circle as evenly spaced arc dashes.
     *
     * @param dashCount   number of dash+gap periods around the circle
     * @param dashRatio   fraction of each period covered by a dash, 0..1
     * @param phaseRadians rotates the dash pattern; animate this for marching ants
     */
    public static void dottedCircle(ShapeRenderer shape, float centerX, float centerY, float radius, int dashCount, float dashRatio, float phaseRadians) {
        float periodRadians = MathUtils.PI2 / dashCount;
        float dashArcRadians = periodRadians * dashRatio;
        int chordsPerDash = Math.max(1, (int) Math.ceil(dashArcRadians / maxChordRadians));
        float chordStepRadians = dashArcRadians / chordsPerDash;

        for (int dash = 0; dash < dashCount; dash++) {
            float dashStart = phaseRadians + dash * periodRadians;
            float previousX = centerX + MathUtils.cos(dashStart) * radius;
            float previousY = centerY + MathUtils.sin(dashStart) * radius;
            for (int chord = 1; chord <= chordsPerDash; chord++) {
                float angle = dashStart + chordStepRadians * chord;
                float x = centerX + MathUtils.cos(angle) * radius;
                float y = centerY + MathUtils.sin(angle) * radius;
                shape.line(previousX, previousY, x, y);
                previousX = x;
                previousY = y;
            }
        }
    }
}
