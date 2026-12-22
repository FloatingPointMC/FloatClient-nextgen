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
    float glint = 0.0;
    if (sweep >= 0.0) {
        // Keep the soft spot local to the pointer. The slower diagonal glint
        // starts and ends beyond the surface, so there is no wraparound flash.
        vec2 delta = (texCoord * size - pointer) / clamp(0.42 * size.x, 22.0, 76.0);
        float along = dot(texCoord, vec2(0.82, 0.18));
        if ((flags & 2) != 0) {
            // The two halves of a step share Y but not X. A vertical reflection
            // keeps their seam invisible as rows change width.
            along = texCoord.y;
            delta.x = (clamp(pointer.x, 0.0, size.x) - pointer.x) / 36.0;
        }
        proximity = max(0.0, 1.0 - dot(delta, delta));
        proximity *= proximity;
        float band = along - mix(-0.32, 1.32, sweep);
        glint = 1.0 - smoothstep(0.0, 0.26, abs(band));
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
    float spec = 0.16 + 0.51 * pow(min(abs(light), 1.0), 4.0) + 0.12 * light;
    float reflection = 0.055 * (1.0 - texCoord.y) + 0.023 * proximity;
    reflection += bevel * bevel * (0.11 + 0.09 * light + 0.14 * proximity + 0.09 * glint);
    // A narrow darker band just inside the lit shoulder gives the lens depth.
    float weight = smoothstep(6.0, 18.0, min(size.x, size.y));
    vec3 body = base * (1.0 - 0.48 * weight * bevel * (1.0 - bevel));
    vec3 color = mix(body, vec3(0.79, 0.73, 1.0), reflection);
    float edge = mix(0.45, 1.0, weight) * rim * min(0.86, spec + 0.26 * proximity + 0.16 * glint);
    fragColor = vec4(mix(color, vec3(0.98, 0.96, 1.0), edge), coverage * opacity);
}
