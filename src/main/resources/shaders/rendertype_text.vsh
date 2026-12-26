#version 150

// The vanilla 1.21.4 text vertex shader, plus the VibeCore HUD anchors.

#moj_import <minecraft:fog.glsl>

//#define HIDE_LEVEL

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    vec3 position = Position;
    bool hidden = false;
    bool anchored = false;
    // only flat screen text; world text is drawn with a perspective projection
    if (ProjMat[3][3] == 1.0) {
        vec2 screen = ceil(vec2(2.0 / ProjMat[0][0], -2.0 / ProjMat[1][1]) - 0.001);
        if (position.y > 5000.0 && position.y < 95000.0) {
            anchored = true;
            // the height carries the anchor number, 10000 pixels per number
            float anchor = floor((position.y + 5000.0) / 10000.0);
            position.y -= anchor * 10000.0;
            float column = mod(anchor - 1.0, 3.0) * 0.5;
            float row = floor((anchor - 1.0) / 3.0) * 0.5;
            position.x += floor(screen.x * column) - floor(screen.x * 0.5);
            position.y += floor(screen.y * row);
        }
#ifdef HIDE_LEVEL
        // the experience level: green or its black outline, just above the hidden experience bar
        ivec3 rgb = ivec3(Color.rgb * 255.0 + 0.5);
        hidden = !anchored && position.y > screen.y - 38.0 && position.y < screen.y - 24.0
                && abs(position.x - screen.x * 0.5) < 24.0
                && (rgb == ivec3(128, 255, 32) || rgb == ivec3(0));
#endif
    }
    gl_Position = hidden ? vec4(2.0, 2.0, 2.0, 1.0) : ProjMat * ModelViewMat * vec4(position, 1.0);

    vertexDistance = fog_distance(position, FogShape);
    vertexColor = Color * texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
}
