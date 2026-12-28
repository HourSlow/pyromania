#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 clipPos;
out float vertexDistance;
out vec4 hazeData;
out vec2 texCoord0;

void main() {
    vec4 viewPos = ModelViewMat * vec4(Position, 1.0);
    clipPos = ProjMat * viewPos;
    gl_Position = clipPos;

    vertexDistance = length(viewPos.xyz);
    hazeData = Color;
    texCoord0 = UV0;
}
