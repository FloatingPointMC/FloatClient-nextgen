#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;

#include <floatclient_nextgen:rounded.glsl>

layout(std140) uniform Parameters {
    vec4 color;
    float topRadius;
    float bottomRadius;
};

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 pixelSize = 1.0 / max(fwidth(texCoord), vec2(1e-5));

    float radius = (texCoord.y < 0.5 ? topRadius : bottomRadius) * min(pixelSize.x, pixelSize.y);

    float d = roundedDistance(texCoord, pixelSize, radius);
    float coverage = roundedCoverage(d);
    // Interior row boundaries share a raster edge and must not fade twice.
    if (radius == 0.0) coverage = 1.0;
    float alpha = coverage * color.a;

    if (alpha <= 0.0) discard;

    fragColor = vec4(
            color.rgb,
            alpha
    );
}
