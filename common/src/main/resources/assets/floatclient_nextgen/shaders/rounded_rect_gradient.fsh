#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#include <floatclient_nextgen:rounded.glsl>

layout(std140) uniform Parameters {
    vec2 rectSize;
    float radius;
    float yLimit;
    uint topArgb;
    uint bottomArgb;
};

vec4 rgba(uint argb) {
    return vec4((argb >> 16u) & 255u, (argb >> 8u) & 255u,
                argb & 255u, argb >> 24u) / 255.0;
}

void main() {
    float gradientFactor = texCoord.y;
    vec4 mixedColor = mix(rgba(topArgb), rgba(bottomArgb), gradientFactor);
    float r = texCoord.y * rectSize.y > yLimit ? 0.0 : radius;
    float smoothedAlpha = mixedColor.a * roundedCoverage(roundedDistance(texCoord, rectSize, r));
    fragColor = vec4(mixedColor.rgb, smoothedAlpha);
}
