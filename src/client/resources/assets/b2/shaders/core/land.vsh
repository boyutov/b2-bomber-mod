#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec3 place;

void main() {
    vec3 pos = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    // open sky and no lamps
    vertexColor = vec4(Color.rgb, 1.0) * texelFetch(Sampler2, ivec2(0, 15), 0);
    // a face belongs to what is behind it: 0 looks up, 1 north, 2 south, 3 west, 4 east
    float face = Color.a * 255.0;
    if (face > 0.5) {
        // far away the depth is so coarse that a wall and the ground in front of it get the same one, and the ground has to win
        gl_Position.z += 4.0e-7 * gl_Position.w;
    }
    vec3 inwards = face < 0.5 ? vec3(0.0, -0.1, 0.0) : face < 1.5 ? vec3(0.0, 0.0, 0.1) : face < 2.5 ? vec3(0.0, 0.0, -0.1) : face < 3.5 ? vec3(0.1, 0.0, 0.0) : vec3(-0.1, 0.0, 0.0);
    place = vec3(Position.x + TextureMat[3].x, Position.y - TextureMat[3].y, Position.z + TextureMat[3].z) + inwards;
}
