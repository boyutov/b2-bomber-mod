#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

// like the entity shader of the game, but the haze between the aircraft and the eye is thinner than the one over the land

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
#ifdef PER_FACE_LIGHTING
in vec4 vertexPerFaceColorBack;
in vec4 vertexPerFaceColorFront;
#else
in vec4 vertexColor;
#endif
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
#ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) {
        discard;
    }
#endif
#ifdef PER_FACE_LIGHTING
    color *= (gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack) * ColorModulator;
#else
    color *= vertexColor * ColorModulator;
#endif
#ifndef EMISSIVE
    color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);
    color *= lightMapColor;
#endif
    float haze = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    // under water, in lava or with blindness nothing is seen through it
    if (FogEnvironmentalEnd >= 200.0) {
        haze *= 0.5;
    }
    // the mist of a rainy night begins behind the eye, and would lie even on a face right in front of the camera
    if (FogEnvironmentalEnd > 32.0) {
        haze *= smoothstep(3.0, 56.0, sphericalVertexDistance);
    }
#ifdef EMISSIVE
    fragColor = vec4(color.rgb, color.a * (1.0 - haze * FogColor.a));
#else
    fragColor = vec4(mix(color.rgb, FogColor.rgb, haze * FogColor.a), color.a);
#endif
}
