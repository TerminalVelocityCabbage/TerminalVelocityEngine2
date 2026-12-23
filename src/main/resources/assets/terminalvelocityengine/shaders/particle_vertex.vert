#version 330

layout (location=0) in vec3 position; // corners of a square, -0.5 to 0.5
layout (location=1) in vec2 textureCoord;

// centroid: under MSAA an edge pixel's center can lie outside the square, and would sample past its piece of the texture
centroid out vec3 outTextureCoord; // and array layer
out vec3 outWorldPosition; // relative to the same origin as viewMatrix
flat out vec4 outColor;
flat out vec4 outLight; // as ParticleRenderNode.light gives it

uniform mat4 projectionMatrix;
uniform mat4 viewMatrix;
// 5 texels per particle: position and size, color, texture corner, piece size and layer, light, rotation
uniform samplerBuffer instanceData;
uniform int firstInstance; // where this draw's particles start

void main() {
    int texel = (firstInstance + gl_InstanceID) * 5;
    vec4 place = texelFetch(instanceData, texel);
    vec4 piece = texelFetch(instanceData, texel + 2);
    float rotation = texelFetch(instanceData, texel + 4).x;
    vec2 corner = mat2(cos(rotation), sin(rotation), -sin(rotation), cos(rotation)) * position.xy * place.w;
    // the view matrix's first two rows are the camera's right and up, so the square faces it
    vec3 right = vec3(viewMatrix[0][0], viewMatrix[1][0], viewMatrix[2][0]);
    vec3 up = vec3(viewMatrix[0][1], viewMatrix[1][1], viewMatrix[2][1]);
    outWorldPosition = place.xyz + right * corner.x + up * corner.y;
    gl_Position = projectionMatrix * viewMatrix * vec4(outWorldPosition, 1.0);
    outTextureCoord = vec3(piece.xy + textureCoord * piece.z, piece.w);
    outColor = texelFetch(instanceData, texel + 1);
    outLight = texelFetch(instanceData, texel + 3);
}
