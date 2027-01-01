#version 330

// the picture in half of its size, and beside each colour how soft it has to be: below a half what is too near, above it what is too far away

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(std140) uniform Film {
    vec4 Lens;
    vec4 Look;
    vec4 Shadow;
    vec4 Bright;
    vec4 Extra;
};

in vec2 texCoord;

out vec4 fragColor;

// Lens: two numbers that turn the depth into blocks, the distance that is sharp, and how soft the rest gets; a circle has at most 15 lines of 720
void main() {
    vec3 c = texture(InSampler, texCoord).rgb;
    float z = Lens.x / (texelFetch(DepthSampler, ivec2(texCoord * DepthSize), 0).r + Lens.y);
    float size = Lens.w < 0.05 ? 0.0 : clamp(Lens.w * (z - Lens.z) / max(z, 0.2), -15.0, 15.0);
    fragColor = vec4(c, 0.5 + size / 30.0);
}
