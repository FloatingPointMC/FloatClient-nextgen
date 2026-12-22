#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

uniform sampler2D inTexture;
uniform sampler2D textureToCheck;
#include <floatclient_nextgen:kawase.glsl>

void main() {
    vec2 uv = texCoord;
    vec2 halfpixel = vec2(inverseWidth, inverseHeight);
    float alpha = 1.0;
    float lens = 0.0;
    if (mode > 0.5) {
        vec4 mask = texture(textureToCheck, texCoord);
        if (mask.a <= 0.0) {
            fragColor = vec4(0.0);
            return;
        }
        alpha = mask.a;
        vec2 normal = 2.0 * (mask.rg - mask.bb);
        lens = min(1.0, length(normal));
        // Refract inward and narrow the filter at the shoulder. The center
        // keeps the full blur, preserving contrast behind labels.
        uv -= normal * halfpixel * 16.0;
        halfpixel *= 1.0 - 0.67 * lens;
    }
    vec4 sum = pyramidSample(uv + vec2(-halfpixel.x * 2.0, 0.0) * offset, true);
    sum += pyramidSample(uv + vec2(-halfpixel.x, halfpixel.y) * offset, true) * 2.0;
    sum += pyramidSample(uv + vec2(0.0, halfpixel.y * 2.0) * offset, true);
    sum += pyramidSample(uv + vec2(halfpixel.x, halfpixel.y) * offset, true) * 2.0;
    sum += pyramidSample(uv + vec2(halfpixel.x * 2.0, 0.0) * offset, true);
    sum += pyramidSample(uv + vec2(halfpixel.x, -halfpixel.y) * offset, true) * 2.0;
    sum += pyramidSample(uv + vec2(0.0, -halfpixel.y * 2.0) * offset, true);
    sum += pyramidSample(uv + vec2(-halfpixel.x, -halfpixel.y) * offset, true) * 2.0;

    vec3 backdrop = sum.rgb / 12.0;
    if (mode > 0.5) {
        float luma = dot(backdrop, vec3(0.2126, 0.7152, 0.0722));
        backdrop *= 1.0 - 0.32 * smoothstep(0.45, 1.0, luma) * (1.0 - lens);
    }
    fragColor = vec4(backdrop, alpha);
}