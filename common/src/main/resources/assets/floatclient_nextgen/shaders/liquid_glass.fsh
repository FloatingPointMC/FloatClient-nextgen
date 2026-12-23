#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#include <floatclient_nextgen:rounded.glsl>

layout(std140) uniform Parameters {
    vec2 size;
    float radius;
    uint tint;
    int flags; // bit 0: mask, bit 1: stepped panel
    float sweep;
    vec2 pointer;
};

void main() {
    float d = roundedDistance(texCoord, size, radius);
    vec2 gradient = vec2(dFdx(d), dFdy(d));
    float pixel = max(length(gradient), 0.0001);
    float coverage = roundedCoverage(d);
    float opacity = float(tint >> 24u) / 255.0;
    float thickness = clamp(radius * 0.86, 1.0, 14.0);
    float bevel = 1.0 - smoothstep(0.0, thickness, -d);
    float proximity = 0.0;
    if (sweep >= 0.0) {
        // Keep the soft spot local to the pointer without periodic sweeping glints.
        vec2 delta = (texCoord * size - pointer) / clamp(0.42 * size.x, 22.0, 76.0);
        if ((flags & 2) != 0) {
            delta.x = (clamp(pointer.x, 0.0, size.x) - pointer.x) / 36.0;
        }
        proximity = max(0.0, 1.0 - dot(delta, delta));
        proximity *= proximity;
    }
    if ((flags & 1) != 0) {
        // Encode a lens normal relative to blue. Alpha blending fades the
        // displacement with the silhouette, including during entrance motion.
        float bend = bevel * (0.56 + 0.34 * smoothstep(2.0, 13.0, thickness) + 0.1 * proximity);
        fragColor = vec4(0.5 + 0.5 * bend * gradient / pixel, 0.5, coverage * opacity);
        return;
    }

    vec3 base = vec3((tint >> 16u) & 255u, (tint >> 8u) & 255u, tint & 255u) / 255.0;
    // Lighting follows GUI axes on both framebuffer orientations. Refraction
    // above stays in the screen-space coordinates of the sampled texture.
    vec2 normal = gradient * vec2(sign(dFdx(texCoord.x)), sign(dFdy(texCoord.y))) / pixel;
    float light = dot(normal, vec2(-0.48, -0.877));
    float rim = 1.0 - smoothstep(0.62, 2.12, -d / pixel);
    float spec = 0.10 + 0.28 * pow(min(abs(light), 1.0), 4.0) + 0.08 * light;
    float reflection = 0.035 * (1.0 - texCoord.y) + 0.018 * proximity;
    reflection += bevel * bevel * (0.06 + 0.05 * light + 0.08 * proximity);
    // A narrow darker band just inside the lit shoulder gives the lens depth.
    float weight = smoothstep(6.0, 18.0, min(size.x, size.y));
    vec3 body = base * (1.0 - 0.48 * weight * bevel * (1.0 - bevel));
    vec3 color = mix(body, vec3(0.92, 0.93, 0.98), reflection);
    float edge = mix(0.35, 0.85, weight) * rim * min(0.46, spec + 0.14 * proximity);
    fragColor = vec4(mix(color, vec3(1.0), edge), coverage * opacity);
}
