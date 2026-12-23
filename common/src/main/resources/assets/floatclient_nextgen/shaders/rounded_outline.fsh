#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#include <floatclient_nextgen:rounded.glsl>

layout(std140) uniform Parameters {
    vec4 color;
    float radiusFraction;
    float thicknessFraction;
};

void main() {
    vec2 pixelSize = 1.0 / max(fwidth(texCoord), vec2(1e-5));
    float minSize = min(pixelSize.x, pixelSize.y);
    float radius = clamp(radiusFraction, 0.0, 0.5) * minSize;
    float thickness = clamp(thicknessFraction, 0.0, 1.0) * minSize;
    float dist = roundedDistance(texCoord, pixelSize, radius);
    float outerAlpha = roundedCoverage(dist);
    float innerAlpha = roundedCoverage(dist + thickness);
    float strokeAlpha = max(outerAlpha - innerAlpha, 0.0) * color.a;
    if (strokeAlpha <= 0.0) {
        discard;
    }
    fragColor = vec4(color.rgb, strokeAlpha);
}
