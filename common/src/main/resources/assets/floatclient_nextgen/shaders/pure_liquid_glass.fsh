#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#include <floatclient_nextgen:rounded.glsl>

layout(std140) uniform Parameters {
    vec2 size;
    float radius;
    uint tint;
    int flags; // bit 0: mask, bit 1: stepped panel, bits 8..15: master alpha
    float sweep;
    vec2 pointer;
};

void main() {
    float d = roundedDistance(texCoord, size, radius);
    vec2 gradient = vec2(dFdx(d), dFdy(d));
    float pixel = max(length(gradient), 0.0001);
    float coverage = roundedCoverage(d);
    float opacity = float(tint >> 24u) / 255.0;
    float masterAlpha = float((flags >> 8) & 255) / 255.0;

    float minDim = min(size.x, size.y);
    float weight = smoothstep(6.0, 18.0, minDim);
    float thickness = clamp(radius * 1.12, 3.0, min(16.0, minDim * 0.42));
    float t = 1.0 - smoothstep(0.0, thickness, -d);
    float bevel = t * t;

    float proximity = 0.0;
    if (sweep >= 0.0) {
        vec2 delta = (texCoord * size - pointer) / clamp(0.42 * size.x, 22.0, 76.0);
        if ((flags & 2) != 0) {
            delta.x = (clamp(pointer.x, 0.0, size.x) - pointer.x) / 36.0;
        }
        proximity = max(0.0, 1.0 - dot(delta, delta));
        proximity *= proximity;
    }

    if ((flags & 1) != 0) {
        float bend = bevel * (0.72 + 0.28 * smoothstep(4.0, 14.0, thickness) + 0.06 * proximity);
        fragColor = vec4(0.5 + 0.5 * bend * gradient / pixel, 0.5, coverage * opacity);
        return;
    }

    vec2 normal = gradient * vec2(sign(dFdx(texCoord.x)), sign(dFdy(texCoord.y))) / pixel;
    float keyLight = dot(normal, normalize(vec2(-0.52, -0.85)));
    float rim = 1.0 - smoothstep(0.55, 2.05, -d / pixel);
    float keySpec = pow(max(0.0, keyLight), 3.0) * 0.58;
    float bounceSpec = pow(max(0.0, -keyLight), 3.0) * 0.20;
    float baseRim = 0.14 + keySpec + bounceSpec + 0.10 * proximity;

    vec3 base = vec3((tint >> 16u) & 255u, (tint >> 8u) & 255u, tint & 255u) / 255.0;
    float bodyAlpha = opacity * masterAlpha;
    float sheen = (0.06 * pow(1.0 - texCoord.y, 2.2) + 0.035 * proximity
            + 0.075 * bevel * (0.45 + 0.55 * max(0.0, keyLight))) * masterAlpha;
    float rimAlpha = mix(0.62, 1.0, weight) * rim * clamp(baseRim, 0.0, 0.72) * masterAlpha;
    float outAlpha = clamp(bodyAlpha + sheen + rimAlpha, 0.0, 1.0);

    vec3 bodyCol = base * (1.0 - 0.35 * bevel * (1.0 - bevel));
    vec3 premul = bodyCol * bodyAlpha + vec3(0.94, 0.96, 1.0) * sheen + vec3(1.0) * rimAlpha;
    vec3 finalRgb = outAlpha > 0.0001 ? clamp(premul / outAlpha, 0.0, 1.0) : vec3(1.0);

    fragColor = vec4(finalRgb, coverage * outAlpha);
}
