#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform Parameters {
    vec2 size;
    float radius;
    uint tint;
    int maskPass;
};

void main() {
    vec2 p = (texCoord - 0.5) * size;
    vec2 q = abs(p) - size * 0.5 + radius;
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    float aa = max(fwidth(d), 0.001);
    float coverage = 1.0 - smoothstep(-aa, 0.0, d);
    float opacity = float(tint >> 24u) / 255.0;
    float bevel = 1.0 - smoothstep(0.0, clamp(radius * 0.75, 2.0, 9.0), -d);
    if (maskPass != 0) {
        // Store the screen-space normal relative to blue, so alpha blending
        // attenuates displacement at the silhouette without shifting the center.
        vec2 slope = vec2(dFdx(d), dFdy(d)) / aa;
        fragColor = vec4(0.5 + 0.5 * bevel * slope, 0.5, coverage * opacity);
        return;
    }

    vec3 base = vec3((tint >> 16u) & 255u, (tint >> 8u) & 255u, tint & 255u) / 255.0;
    vec2 n = sign(p) * max(q, 0.0);
    n /= max(length(n), 0.001);
    float light = dot(n, vec2(-0.55, -0.835));
    float rim = 1.0 - smoothstep(0.25, 0.75 + aa, -d);
    float specular = rim * (0.12 + 0.72 * pow(abs(light), 4.0) + 0.14 * light);
    float reflection = 0.12 * pow(1.0 - texCoord.y, 3.0) + 0.12 * bevel * bevel;
    vec3 color = mix(base, vec3(0.79, 0.73, 1.0), reflection);
    fragColor = vec4(mix(color, vec3(1.0), specular), coverage * opacity);
}
