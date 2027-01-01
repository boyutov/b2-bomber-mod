#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

#ifdef MASKED
uniform sampler2D Sampler0;
#endif

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec3 place;

out vec4 fragColor;

void main() {
#ifdef MASKED
    // the game draws this part of the chunk itself
    vec4 drawn = texelFetch(Sampler0, ivec2(floor(place.xz / 16.0)) & 255, 0);
    int section = clamp(int(floor(place.y / TextureMat[3].w)), 0, 31);
    int bits = int(drawn[section / 8] * 255.0 + 0.5);
    if ((bits >> (section % 8) & 1) != 0) {
        discard;
    }
#endif
    vec4 color = vec4(vertexColor.rgb, 1.0) * ColorModulator;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
