package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import org.joml.Quaternionf;
import org.joml.Vector3dc;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.random.RandomGenerator;

/**
 * Simulates every live particle on the CPU. Bursts and emitters can be started from any thread; the particles themselves belong
 * to the thread that calls {@link #update}, which must be the one that draws them.
 */
public class ParticleManager {

    private static final float MAX_STEP = 0.1f; // seconds; a longer frame slows particles down rather than flinging them
    private static final float REST_SPEED = 0.5f; // units per second; slower landings don't bounce, so particles come to rest

    private final Registry<ParticleEffect> effects;
    private final RandomGenerator random;
    private final Queue<ParticleEmission> bursts = new ConcurrentLinkedQueue<>();
    private final List<ParticleEmitter> emitters = new CopyOnWriteArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private volatile ParticleCollider collider;
    private volatile int maxParticles = 16384;
    private volatile boolean clearing;
    // scratch for spawn
    private final Vector3f start = new Vector3f(), outward = new Vector3f();
    private final Quaternionf turn = new Quaternionf();

    public ParticleManager(Registry<ParticleEffect> effects) {
        this(effects, RandomGenerator.getDefault());
    }

    public ParticleManager(Registry<ParticleEffect> effects, RandomGenerator random) {
        this.effects = effects;
        this.random = random;
    }

    /**
     * @param effect A registered effect's identifier
     * @return An emission of it to set up, then pass to {@link #burst} or {@link #start}
     */
    public ParticleEmission emission(Identifier effect, Vector3dc position) {
        var found = effects.get(effect);
        if (found == null) Log.crash("No particle effect is registered as " + effect + ", only " + effects.getRegistryContents().keySet());
        return new ParticleEmission(found, position);
    }

    /**
     * Emits particles all at once, on the next update
     */
    public void burst(ParticleEmission emission) {
        requireSprites(emission);
        bursts.add(emission);
    }

    /**
     * Emits particles at the effect's rate until the emitter returned is stopped
     */
    public ParticleEmitter start(ParticleEmission emission) {
        requireSprites(emission);
        var emitter = new ParticleEmitter(emission);
        emitters.add(emitter);
        return emitter;
    }

    // Checked where the mistake is made rather than on the updating thread later
    private static void requireSprites(ParticleEmission emission) {
        if (emission.sprites.isEmpty()) throw new IllegalArgumentException("Nothing to draw particles with: give the effect textures or the emission sprites");
    }

    /**
     * Moves every particle on, drops those whose time is up and emits new ones
     * @param seconds The time since the last update
     */
    public void update(float seconds) {
        if (clearing) {
            clearing = false;
            particles.clear();
        }
        float step = Math.min(seconds, MAX_STEP);
        var solid = collider;
        for (int i = particles.size() - 1; i >= 0; i--) {
            var particle = particles.get(i);
            particle.age += step;
            if (particle.age < particle.lifetime) {
                move(particle, step, solid);
                particle.evaluate();
                continue;
            }
            // the last one takes its place, already moved, so nothing shifts down
            var last = particles.removeLast();
            if (i < particles.size()) particles.set(i, last);
        }
        emitters.removeIf(ParticleEmitter::isStopped);
        for (var emitter : emitters) spawn(emitter.emission, emitter.advance(step));
        for (var burst = bursts.poll(); burst != null; burst = bursts.poll()) {
            var effect = burst.effect;
            spawn(burst, burst.count >= 0 ? burst.count : effect.minBurst + random.nextInt(effect.maxBurst - effect.minBurst + 1));
        }
    }

    private static void move(Particle particle, float seconds, ParticleCollider collider) {
        var effect = particle.effect;
        for (var influence : effect.influences) influence.apply(particle, seconds);
        particle.rotation += particle.spin * seconds;
        var velocity = particle.velocity;
        if (!effect.collides || collider == null) {
            particle.position.add(velocity.x * seconds, velocity.y * seconds, velocity.z * seconds);
            return;
        }
        particle.onGround = false;
        // one axis at a time, so particles slide along what they hit
        for (int i = 0; i < 3; i++) {
            int axis = i == 0 ? 1 : i == 1 ? 0 : 2; // y first, to know the ground before sliding on it
            double wanted = velocity.get(axis) * seconds;
            if (wanted == 0) continue;
            double moved = collider.sweep(particle.position, particle.radius, axis, wanted);
            particle.position.setComponent(axis, particle.position.get(axis) + moved);
            if (moved == wanted) continue;
            float speed = velocity.get(axis);
            velocity.setComponent(axis, Math.abs(speed) < REST_SPEED ? 0 : -speed * effect.bounce);
            if (axis == 1 && wanted < 0) particle.onGround = true;
        }
        if (!particle.onGround) return;
        float kept = (float) Math.exp(-effect.friction * seconds);
        velocity.x *= kept;
        velocity.z *= kept;
        particle.spin *= kept;
    }

    private void spawn(ParticleEmission emission, int count) {
        var effect = emission.effect;
        turn.rotationTo(0, 1, 0, emission.direction.x, emission.direction.y, emission.direction.z);
        for (int i = 0; i < count && particles.size() < maxParticles; i++) {
            var particle = new Particle(effect);
            effect.shape.sample(random, start, outward);
            turn.transform(start.mul(emission.scale));
            turn.transform(outward);
            particle.origin.set(emission.position);
            particle.position.set(emission.position).add(start);
            particle.velocity.set(outward).mul(effect.speed.pick(random.nextFloat())).add(effect.velocity).add(emission.velocity)
                    .add(either(effect.spread.x()), either(effect.spread.y()), either(effect.spread.z()));
            particle.lifetime = effect.lifetime.pick(random.nextFloat());
            particle.seed = random.nextFloat();
            particle.baseSize = effect.startSize.pick(random.nextFloat());
            particle.spin = effect.spin.pick(random.nextFloat());
            if (effect.turned) particle.rotation = random.nextFloat() * 2 * (float) Math.PI;
            particle.sprite = emission.sprites.get(random.nextInt(emission.sprites.size()));
            if (effect.piece > 0) {
                particle.u = random.nextInt(effect.textureSize - effect.piece + 1) / (float) effect.textureSize;
                particle.v = random.nextInt(effect.textureSize - effect.piece + 1) / (float) effect.textureSize;
            }
            particle.evaluate();
            particles.add(particle);
        }
    }

    // Up to amount either way
    private float either(float amount) {
        return (random.nextFloat() * 2 - 1) * amount;
    }

    /**
     * Stops every emitter and removes every particle, on the next update, as when changing worlds
     */
    public void clear() {
        bursts.clear();
        emitters.clear();
        clearing = true;
    }

    /**
     * @param collider What particles that collide land on, or null for nothing
     */
    public void setCollider(ParticleCollider collider) {
        this.collider = collider;
    }

    /**
     * @param maxParticles How many can be alive at once; no more are emitted until some die
     */
    public void setMaxParticles(int maxParticles) {
        this.maxParticles = maxParticles;
    }

    /**
     * @return Every live particle, only to be read from the thread that updates them
     */
    public List<Particle> getParticles() {
        return Collections.unmodifiableList(particles);
    }

    public Registry<ParticleEffect> getEffects() {
        return effects;
    }
}
