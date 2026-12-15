#ifdef GL_ES
precision mediump float;
#endif

varying vec4 v_color;
varying vec2 v_texCoords;
uniform sampler2D u_texture;
uniform float u_blend;
uniform float u_invert;
uniform float u_grayscale;

void main() {
    vec4 color = v_color * texture2D(u_texture, v_texCoords);
    if (u_invert > 0.0) {
        //invert for hyperspace
        color.rgb = 1.0 - color.rgb;
    } else if (u_grayscale > 0.0) {
        //full grayscale on player death
        float grey = (0.21 * color.r + 0.71 * color.g + 0.07 * color.b) / 3.0;
        color.rgb = vec3(grey);
    } else {
        //grayscale with weighted luminosity scaling
        float avg = (0.21 * color.r + 0.71 * color.g + 0.07 * color.b) / 3.0;
        //float avg = (color.r + color.g + color.b) / 3.0;
        color = mix(color, vec4(avg, avg, avg, color.a), u_blend);
    }
    gl_FragColor = color;
}