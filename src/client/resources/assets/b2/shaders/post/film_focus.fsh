#version 330

// a lens: what is nearer or farther away than the thing that matters is taken from the soft picture

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D SoftSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
    vec2 SoftSize;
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

void main() {
    vec3 sharp = texture(InSampler, texCoord).rgb;
    if (Lens.w < 0.05) {
        fragColor = vec4(sharp, 1.0);
        return;
    }
    float z = Lens.x / (texelFetch(DepthSampler, ivec2(texCoord * DepthSize), 0).r + Lens.y);
    float size = Lens.w * abs(z - Lens.z) / max(z, 0.2);
    vec4 soft = texture(SoftSampler, texCoord);
    // the last number tells how much may shine here: a face close to the camera is no lamp
    fragColor = vec4(mix(sharp, soft.rgb, max(smoothstep(0.7, 2.6, size), soft.a)), mix(0.22, 1.0, smoothstep(2.2, 9.0, z)));
}
