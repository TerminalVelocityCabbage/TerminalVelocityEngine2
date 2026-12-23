// Samples a texture array with crisp texels up close. Some drivers (Intel) ignore GL_NEAREST once anisotropic filtering is on
// and blend neighboring texels, so each axis that covers less than a texel per pixel samples the texel's exact center, where
// there is nothing to blend. Axes covering more are left to anisotropic filtering.
// dx, dy: dFdx and dFdy of at.xy, taken by the caller outside any branch
vec4 textureNearest(sampler2DArray textures, vec3 at, vec2 dx, vec2 dy) {
    vec2 size = vec2(textureSize(textures, 0).xy);
    vec2 texel = at.xy * size;
    vec2 footprint = max(abs(dx), abs(dy)) * size; // texels per pixel
    texel = mix(floor(texel) + 0.5, texel, step(1.0, footprint));
    return textureGrad(textures, vec3(texel / size, at.z), dx, dy);
}
