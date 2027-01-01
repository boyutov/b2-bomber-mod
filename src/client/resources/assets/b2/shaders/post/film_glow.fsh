#version 330

// what shines in the picture, small and soft: first only the bright parts are kept, then they are spread to the sides and up and down

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform Spread {
    vec2 Step;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    if (Step.x + Step.y < 0.5) {
        // four places, or small lamps would flicker when the camera moves
        vec2 px = 0.5 / OutSize;
        vec3 c = texture(InSampler, texCoord + vec2(-px.x, -px.y)).rgb + texture(InSampler, texCoord + vec2(px.x, -px.y)).rgb
                + texture(InSampler, texCoord + vec2(-px.x, px.y)).rgb + texture(InSampler, texCoord + px).rgb;
        c *= 0.25;
        float light = max(c.r, max(c.g, c.b));
        fragColor = vec4(c * smoothstep(0.76, 1.06, light), 1.0);
        return;
    }
    vec3 sum = texture(InSampler, texCoord).rgb * 0.16;
    vec2 way = Step * 1.6 / InSize;
    for (int i = 1; i < 9; i++) {
        float k = 0.15 * exp(-float(i * i) / 26.0);
        sum += (texture(InSampler, texCoord + way * float(i)).rgb + texture(InSampler, texCoord - way * float(i)).rgb) * k;
    }
    fragColor = vec4(sum, 1.0);
}
