#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

uniform sampler2D inTexture;
uniform sampler2D textureToCheck;

layout(std140) uniform Parameters {
    float refractStrength;
    float dispersion;
    float inverseWidth;
    float inverseHeight;
};

void main() {
    vec4 mask = texture(textureToCheck, texCoord);
    if (mask.a <= 0.001) {
        fragColor = vec4(0.0);
        return;
    }

    vec2 normal = 2.0 * (mask.rg - mask.bb);
    float lens = min(1.0, length(normal));
    vec2 px = vec2(inverseWidth, inverseHeight);
    vec2 disp = normal * px * refractStrength;
    vec2 ca = disp * (dispersion * lens);

    vec2 uvMin = px * 1.5;
    vec2 uvMax = 1.0 - uvMin;
    vec2 uvR = clamp(texCoord - disp - ca, uvMin, uvMax);
    vec2 uvG = clamp(texCoord - disp, uvMin, uvMax);
    vec2 uvB = clamp(texCoord - disp + ca, uvMin, uvMax);

    vec3 col = vec3(
        texture(inTexture, uvR).r,
        texture(inTexture, uvG).g,
        texture(inTexture, uvB).b
    );

    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(luma), col, 1.14);
    col *= 1.0 - 0.24 * smoothstep(0.42, 0.95, luma) * (1.0 - 0.65 * lens);
    col += vec3(0.06, 0.07, 0.09) * lens * lens;

    fragColor = vec4(clamp(col, 0.0, 1.0), mask.a);
}
