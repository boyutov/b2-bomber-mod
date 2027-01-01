#version 330

// every point of the picture is spread to a circle

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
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

const int COUNT = 30;
const float MOST = 15.0;

void main() {
    vec4 here = texture(InSampler, texCoord);
    if (Lens.w < 0.05) {
        fragColor = vec4(here.rgb, 0.0);
        return;
    }
    float own = (here.a * 2.0 - 1.0) * MOST;
    // measured in lines of a picture that is 720 lines high
    vec2 px = vec2(OutSize.y / OutSize.x, 1.0) / 720.0;
    vec2 cell = texCoord * OutSize;
    float turn = 6.2831853 * fract(52.9829189 * fract(dot(cell, vec2(0.06711056, 0.00583715))));
    vec3 color = here.rgb;
    float total = 1.0;
    float over = 0.0;
    for (int i = 0; i < COUNT; i++) {
        float radius = sqrt((float(i) + 0.5) / float(COUNT)) * MOST;
        float a = float(i) * 2.39996323 + turn;
        vec4 there = texture(InSampler, texCoord + vec2(cos(a), sin(a)) * px * radius);
        float size = (there.a * 2.0 - 1.0) * MOST;
        float wide = abs(size);
        // the soft land behind somebody must not run over him
        if (size > own) {
            wide = min(wide, abs(own) * 2.0);
        }
        float k = smoothstep(radius - 1.6, radius + 1.6, wide);
        color += mix(color / total, there.rgb, k);
        total += 1.0;
        // but what is too near runs over everything
        over += size < -1.0 ? k : 0.0;
    }
    fragColor = vec4(color / total, clamp(over / float(COUNT) * 2.2, 0.0, 1.0));
}
