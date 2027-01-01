#version 330

// the colours of a film: glow, contrast, cold shadows or warm lights, darker corners and a little grain

uniform sampler2D InSampler;
uniform sampler2D GlowSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 GlowSize;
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

// Look: brightness, contrast, colour, corners. Extra: grain, glow, a number that changes with every picture, black and white
void main() {
    vec4 all = texture(InSampler, texCoord);
    vec3 c = all.rgb;
    vec3 glow = texture(GlowSampler, texCoord).rgb;
    c += glow * Extra.y * all.a * (1.0 - c * 0.6);
    c *= Look.x;
    float light = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(vec3(light), c, Look.z);
    vec3 s = clamp(c, 0.0, 1.0);
    c = mix(c, s * s * (3.0 - 2.0 * s), Look.y);
    c *= mix(Shadow.rgb, Bright.rgb, smoothstep(0.05, 0.75, light));
    vec2 off = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    c *= 1.0 - Look.w * smoothstep(0.30, 1.05, length(off));
    vec2 cell = floor(texCoord * OutSize / max(1.0, OutSize.y / 720.0));
    float grain = fract(sin(dot(cell + Extra.z, vec2(12.9898, 78.233))) * 43758.5453);
    c += (grain - 0.5) * Extra.x * (1.0 - light * 0.6);
    if (Extra.w > 0.5) {
        // one or two pictures of pure black and white, for the moment of a blow
        float ink = smoothstep(0.24, 0.27, light + (grain - 0.5) * 0.10);
        c = Extra.w > 1.5 ? vec3(0.96) * (1.0 - ink) + vec3(0.03) : vec3(0.97) * ink + vec3(0.02);
    }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
