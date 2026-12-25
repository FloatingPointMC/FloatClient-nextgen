#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

uniform sampler2D inTexture;

layout(std140) uniform Parameters {
    float p0;
    float p1;
    float p2;
    float p3;
};

void main() {
    fragColor = vec4(texture(inTexture, texCoord).rgb, 1.0) + vec4(0.0 * p0);
}
