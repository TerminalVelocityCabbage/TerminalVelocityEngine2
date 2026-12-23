#version 330

centroid in vec3 outTextureCoord; // matches the vertex shader's centroid qualifier
in vec3 outWorldPosition;
flat in vec4 outColor;
flat in vec4 outLight;

out vec4 fragColor;

uniform sampler2DArray textureSampler;
uniform int blendMode; // ParticleEffect.Blend's ordinal: 0 cutout, 1 alpha, 2 additive

void main() {
    vec4 color = texture(textureSampler, outTextureCoord) * outColor;
    if (color.a < (blendMode == 0 ? 0.5 : 0.004)) discard;
    fragColor = vec4(color.rgb * outLight.rgb, blendMode == 0 ? 1.0 : color.a);
}
