# TVE Particles

Particles are simulated on the CPU, so their behavior can be any Java code and they can collide with your world, and drawn with instancing, one draw call per run of particles that share a texture array and blend.

## Setting up

1. Put the particles' textures in a texture array (`ConfigureTexturesEvent.registerTextureArray`) and load it in your scene. Textures of one array are all the same size.
2. Create `ParticleSystem` in your `EntitySystemRegistrationEvent` listener, and add it to a routine of your render graph.
3. Extend `ParticleRenderNode`, saying where the camera is, and add it to the render graph after everything solid, with `ParticleRenderNode.shader()` as its shader config. The engine's resource source must be registered for its shaders to be found.
4. If particles should land on things, give `ClientBase.getParticleManager()` a `ParticleCollider`. `ParticleCollider.boxes` is enough for a small scene.

To light or fog particles, override `light` and use your own fragment shader through `ParticleRenderNode.shader(Identifier)`, starting from `particle_fragment.frag`. If other passes must come between solid and see-through particles, such as water, use two nodes that override `draws`.

## Defining an effect

```java
public static void registerEffects(ParticleEffectRegistrationEvent event) {
    SPARKS = event.registerEffect(ID, "sparks", ParticleEffect.builder(PARTICLE_TEXTURES)
            .textures(SPARK)
            .blend(ParticleEffect.Blend.ADDITIVE)
            .shape(SpawnShape.cone(0.6f))
            .burst(20, 40)
            .lifetime(0.5f, 1.2f)
            .speed(3, 8)
            .size(0.05f, 0.1f).sizeOverLife(Curve.linear(1, 0))
            .influences(new ParticleInfluence.Gravity(12), new ParticleInfluence.Drag(0.5f))
            .collide(0.6f, 1)
            .build());
}
```

| Part | Options |
| --- | --- |
| `SpawnShape` | `point`, `cube`, `box`, `sphere`, `sphereSurface`, `disc`, `ring`, `cone`, or a function. Shapes face up; an emission turns and scales them |
| `ParticleInfluence` | `Gravity`, `Drag` (with moving air, wind), `Attractor`, `Vortex`, `Turbulence`, or a function |
| `ParticleMotion` | A function of a particle's age that offsets where it is drawn, for paths such as a helix. It isn't collided |
| `Curve`, `ColorCurve` | Size, color and opacity over a particle's life |
| `ParticleSprite` | One texture, or several played as an animation. `texturePiece` shows a random piece of it instead of the whole |
| `Blend` | `CUTOUT`, `ALPHA` (sorted every frame) and `ADDITIVE` |

## Emitting it

```java
var particles = ClientBase.getInstance().getParticleManager();
particles.burst(particles.emission(SPARKS, position).direction(normal));

var emitter = particles.start(particles.emission(SMOKE, chimney)); // at the effect's rate
emitter.moveTo(elsewhere);
emitter.stop();
```

Any thread may emit. An emission can also replace the effect's count and sprites, as when a broken block throws out pieces of its own texture.

TVETest has a scene with controls for every option: run its client with the argument `particles`, or its Gradle task `:GameClient:runParticles`.
