#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out float vertexDistance;
out vec2 texCoord0;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 vLocalUV;
flat out int vMode;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);

    vertexDistance = fog_distance(Position, FogShape);
    texCoord0 = UV0;
    vertexColor = Color;

    int cornerIdx = UV2.x & 3;
    vMode = UV2.y & 3;
    ivec2 cleanUV2 = ivec2(UV2.x & ~15, UV2.y & ~15);
    lightMapColor = texelFetch(Sampler2, cleanUV2 / 16, 0);

    if (cornerIdx == 0) {
        vLocalUV = vec2(-1.0, -1.0);
    } else if (cornerIdx == 1) {
        vLocalUV = vec2(1.0, -1.0);
    } else if (cornerIdx == 2) {
        vLocalUV = vec2(1.0, 1.0);
    } else {
        vLocalUV = vec2(-1.0, 1.0);
    }
}
