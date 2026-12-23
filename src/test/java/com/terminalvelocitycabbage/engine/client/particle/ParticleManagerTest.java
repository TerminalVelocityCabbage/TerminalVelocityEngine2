package com.terminalvelocitycabbage.engine.client.particle;

import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.registry.Registry;
import com.terminalvelocitycabbage.engine.util.Color;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class ParticleManagerTest {

    private static final Identifier ARRAY = new Identifier("test", "texture_array", "a"), DUST = new Identifier("test", "texture", "dust"), ASH = new Identifier("test", "texture", "ash");
    private static final float STEP = 1 / 60f;

    private final ParticleManager particles = new ParticleManager(new Registry<>(), new Random(1));

    private static ParticleEffect.Builder effect() {
        return ParticleEffect.builder(ARRAY).textures(DUST);
    }

    private void run(float seconds) {
        for (int i = 0; i < Math.round(seconds / STEP); i++) particles.update(STEP);
    }

    @Test
    void burstsWithinItsCountAndDiesOnTime() {
        particles.burst(new ParticleEmission(effect().burst(5, 9).lifetime(0.5f, 1).build(), new Vector3d()));
        particles.update(STEP);
        int count = particles.getParticles().size();
        assertTrue(count >= 5 && count <= 9, "burst " + count);
        run(1.1f);
        assertTrue(particles.getParticles().isEmpty());
    }

    @Test
    void emitsAtItsRateUntilStopped() {
        var emitter = particles.start(new ParticleEmission(effect().rate(30).lifetime(100, 100).build(), new Vector3d()));
        run(2);
        assertEquals(60, particles.getParticles().size(), 1);
        int before = particles.getParticles().size();
        emitter.stop();
        run(1);
        assertEquals(before, particles.getParticles().size());
    }

    @Test
    void neverPassesTheLimit() {
        particles.setMaxParticles(10);
        particles.burst(new ParticleEmission(effect().burst(50, 50).build(), new Vector3d()));
        particles.update(STEP);
        assertEquals(10, particles.getParticles().size());
    }

    @Test
    void fallsUnderGravity() {
        particles.burst(new ParticleEmission(effect().burst(1, 1).lifetime(5, 5).influences(new ParticleInfluence.Gravity(10)).build(), new Vector3d(0, 100, 0)));
        particles.update(0);
        run(1);
        assertEquals(-10, particles.getParticles().getFirst().velocity.y, 0.01);
        assertEquals(95, particles.getParticles().getFirst().position.y, 0.2);
    }

    @Test
    void landsAndComesToRestOnTheGround() {
        particles.setCollider(ParticleCollider.boxes(List.of(new ParticleCollider.Box(-50, -1, -50, 50, 0, 50))));
        particles.burst(new ParticleEmission(effect().burst(40, 40).shape(SpawnShape.cube(1)).speed(1, 3).size(0.2f, 0.2f).lifetime(20, 20)
                .influences(new ParticleInfluence.Gravity(20)).collide(0.3f, 6).build(), new Vector3d(0, 3, 0)));
        for (int i = 0; i < 600; i++) {
            particles.update(STEP);
            for (var particle : particles.getParticles()) assertTrue(particle.position.y >= 0.1 - 1e-3, "sank to " + particle.position.y);
        }
        for (var particle : particles.getParticles()) {
            assertTrue(particle.onGround);
            assertEquals(0.1, particle.position.y, 1e-2);
            assertEquals(0, particle.velocity.length(), 0.35); // a frame of gravity at most
        }
    }

    @Test
    void shrinkingParticlesSettleWithoutSinking() {
        particles.setCollider(ParticleCollider.boxes(List.of(new ParticleCollider.Box(-50, -1, -50, 50, 0, 50))));
        particles.burst(new ParticleEmission(effect().burst(1, 1).size(0.4f, 0.4f).lifetime(2, 2).sizeOverLife(Curve.linear(1, 0))
                .influences(new ParticleInfluence.Gravity(20)).collide(0, 6).build(), new Vector3d(0, 1, 0)));
        run(1.8f);
        var particle = particles.getParticles().getFirst();
        assertEquals(particle.size / 2, particle.position.y, 0.02);
    }

    @Test
    void stopsAtWallsButStillFalls() {
        particles.setCollider(ParticleCollider.boxes(List.of(new ParticleCollider.Box(1, -100, -5, 2, 100, 5))));
        particles.burst(new ParticleEmission(effect().burst(1, 1).lifetime(5, 5).size(0.2f, 0.2f).velocity(new Vector3f(5, 0, 0), new Vector3f())
                .influences(new ParticleInfluence.Gravity(10)).collide(0, 0).build(), new Vector3d()));
        run(1);
        assertEquals(0.9, particles.getParticles().getFirst().position.x, 1e-6);
        assertTrue(particles.getParticles().getFirst().position.y < -3);
    }

    @Test
    void motionPlacesParticlesByTheirAge() {
        particles.burst(new ParticleEmission(effect().burst(1, 1).lifetime(5, 5).motion((particle, dest) -> dest.set(particle.age * 2, 0, 0)).build(), new Vector3d()));
        particles.update(0);
        run(1);
        assertEquals(2, particles.getParticles().getFirst().offset.x, 0.01);
        assertEquals(0, particles.getParticles().getFirst().position.x);
    }

    @Test
    void shapesFaceTheEmissionsDirection() {
        particles.burst(new ParticleEmission(effect().burst(30, 30).shape(SpawnShape.disc(2)).speed(1, 1).build(), new Vector3d(5, 0, 0)).direction(new Vector3f(-3, 0, 0)));
        particles.burst(new ParticleEmission(effect().burst(30, 30).shape(SpawnShape.cone(0.3f)).speed(1, 1).build(), new Vector3d()).direction(new Vector3f(0, -1, 0)));
        particles.update(STEP);
        for (var particle : particles.getParticles().subList(0, 30)) {
            assertEquals(5, particle.position.x, 1e-5);
            assertEquals(-1, particle.velocity.x, 1e-5);
        }
        for (var particle : particles.getParticles().subList(30, 60)) assertTrue(particle.velocity.y <= -Math.cos(0.31));
    }

    @Test
    void picksWholeTexelPiecesInsideTheTexture() {
        particles.burst(new ParticleEmission(effect().burst(200, 200).texturePiece(4, 16).build(), new Vector3d()));
        particles.update(STEP);
        for (var particle : particles.getParticles()) {
            assertEquals(Math.rint(particle.getU() * 16), particle.getU() * 16);
            assertTrue(particle.getU() + particle.effect.getPieceSize() <= 1 && particle.getV() + particle.effect.getPieceSize() <= 1);
        }
    }

    @Test
    void playsFramesOverItsLife() {
        particles.burst(new ParticleEmission(ParticleEffect.builder(ARRAY).sprites(new ParticleSprite(DUST, ASH)).burst(1, 1).lifetime(1, 1).build(), new Vector3d()));
        particles.update(0);
        assertEquals(DUST, particles.getParticles().getFirst().getTexture());
        run(0.75f);
        assertEquals(ASH, particles.getParticles().getFirst().getTexture());
    }

    @Test
    void refusesToEmitWithNothingToDraw() {
        var bare = new ParticleEmission(ParticleEffect.builder(ARRAY).build(), new Vector3d());
        assertThrows(IllegalArgumentException.class, () -> particles.burst(bare));
        particles.burst(bare.sprites(List.of(new ParticleSprite(DUST))));
    }

    @Test
    void clearRemovesEverything() {
        particles.start(new ParticleEmission(effect().rate(100).build(), new Vector3d()));
        run(0.5f);
        particles.clear();
        run(0.5f);
        assertTrue(particles.getParticles().isEmpty());
    }

    @Test
    void curvesInterpolate() {
        var hold = Curve.keys(0, 1, 0.5f, 1, 1, 0);
        assertEquals(1, hold.at(0.3f));
        assertEquals(0.5f, hold.at(0.75f), 1e-6);
        assertEquals(0, hold.at(1));
        var dest = new Vector4f();
        ColorCurve.gradient(new Color(1f, 0f, 0f, 1f), new Color(0f, 1f, 0f, 1f), new Color(0f, 0f, 1f, 0f)).at(0.75f, dest);
        assertTrue(dest.equals(new Vector4f(0, 0.5f, 0.5f, 0.5f), 1e-6f), dest.toString());
        ColorCurve.gradient(new Color(1f, 1f, 1f, 1f)).at(1, dest);
        assertEquals(new Vector4f(1), dest);
    }
}
