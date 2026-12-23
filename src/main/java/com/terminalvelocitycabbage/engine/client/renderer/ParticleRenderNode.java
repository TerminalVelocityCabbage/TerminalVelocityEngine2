package com.terminalvelocitycabbage.engine.client.renderer;

import com.terminalvelocitycabbage.engine.TerminalVelocityEngine;
import com.terminalvelocitycabbage.engine.client.ClientBase;
import com.terminalvelocitycabbage.engine.client.particle.Particle;
import com.terminalvelocitycabbage.engine.client.particle.ParticleEffect.Blend;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexAttribute;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexFormat;
import com.terminalvelocitycabbage.engine.client.renderer.materials.TextureArray;
import com.terminalvelocitycabbage.engine.client.renderer.materials.TextureBuffer;
import com.terminalvelocitycabbage.engine.client.renderer.model.Mesh;
import com.terminalvelocitycabbage.engine.client.renderer.shader.Shader;
import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgram;
import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgramConfig;
import com.terminalvelocitycabbage.engine.client.renderer.shader.Uniform;
import com.terminalvelocitycabbage.engine.client.scene.Scene;
import com.terminalvelocitycabbage.engine.client.window.WindowProperties;
import com.terminalvelocitycabbage.engine.filesystem.resources.ResourceCategory;
import com.terminalvelocitycabbage.engine.graph.RenderNode;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import com.terminalvelocitycabbage.engine.util.HeterogeneousMap;
import org.joml.Matrix4f;
import org.joml.Vector3dc;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.lwjgl.opengl.GL11.*;

/**
 * Draws the client's live particles as squares that face the camera, with one instanced call per run of particles that share a
 * texture array and blend. Subclasses say where the camera is and how particles are lit. A game with several passes can use more
 * than one, each drawing some of the blends: see-through particles belong after everything solid.
 */
public abstract class ParticleRenderNode extends RenderNode {

    public static final VertexFormat FORMAT = VertexFormat.builder()
            .addElement(VertexAttribute.XYZ_POSITION)
            .addElement(VertexAttribute.UV)
            .build();

    private static final int INSTANCE_DATA_UNIT = 1; // the texture array is on unit 0
    private static final int INSTANCE_FLOATS = 5 * 4; // the texels particle_vertex.vert reads

    private final Mesh square = new Mesh(FORMAT, new float[] {
            -0.5f, 0.5f, 0, 0, 0,
            -0.5f, -0.5f, 0, 0, 1,
            0.5f, -0.5f, 0, 1, 1,
            0.5f, 0.5f, 0, 1, 0}, new int[] {0, 1, 3, 3, 1, 2});
    private final List<Drawn> drawn = new ArrayList<>(); // reused frame to frame
    private final Vector4f light = new Vector4f(); // scratch
    private FloatBuffer instances = floats(256 * INSTANCE_FLOATS); // grown as needed
    private TextureBuffer instanceData; // created on the first draw, on the thread that owns the GL context

    // A particle to draw, and how far in front of the camera it is
    private record Drawn(Particle particle, float depth) {}

    public ParticleRenderNode(ShaderProgramConfig config) {
        super(config);
    }

    /**
     * A config for these nodes that lights particles by the color {@link #light} gives.
     */
    public static ShaderProgramConfig shader() {
        return shader(ResourceCategory.SHADER.identifierOf(TerminalVelocityEngine.ID, "particle_fragment")).build();
    }

    /**
     * A config with the game's own fragment shader, to add more uniforms to. See particle_fragment.frag for its inputs.
     */
    public static ShaderProgramConfig.Builder shader(Identifier fragmentShader) {
        var config = ShaderProgramConfig.builder()
                .vertexFormat(FORMAT)
                .addShader(Shader.Type.VERTEX, ResourceCategory.SHADER.identifierOf(TerminalVelocityEngine.ID, "particle_vertex"))
                .addShader(Shader.Type.FRAGMENT, fragmentShader);
        for (String uniform : new String[] {"textureSampler", "projectionMatrix", "viewMatrix", "instanceData", "firstInstance", "blendMode"}) config.addUniform(new Uniform(uniform));
        return config;
    }

    /**
     * @return Whether there is a camera to draw from yet
     */
    protected boolean isReady() {
        return true;
    }

    protected abstract Matrix4f getProjectionMatrix();

    /**
     * @return The view matrix, which takes positions relative to {@link #getOrigin}
     */
    protected abstract Matrix4f getViewMatrix();

    /**
     * @return The world position everything is drawn relative to, near the camera in large worlds
     */
    protected abstract Vector3dc getOrigin();

    /**
     * @return Whether this node draws particles of this blend
     */
    protected boolean draws(Blend blend) {
        return true;
    }

    /**
     * Gives the light at a particle, which reaches the fragment shader as outLight. The engine's shader multiplies by its rgb
     */
    protected void light(Particle particle, Vector4f dest) {
        dest.set(1);
    }

    /**
     * Sets the uniforms a game's own shader adds, with the shader bound
     */
    protected void setUniforms(ShaderProgram shader, WindowProperties properties) {
    }

    @Override
    public void execute(Scene scene, WindowProperties properties, HeterogeneousMap renderConfig, long deltaTime) {
        if (!isReady()) return;
        collect();
        if (drawn.isEmpty()) return;
        pack();

        if (instanceData == null) instanceData = new TextureBuffer(new float[4]);
        instanceData.upload(instances);
        var shader = getShaderProgram();
        shader.bind();
        setUniforms(shader, properties);
        shader.getUniform("projectionMatrix").setUniform(getProjectionMatrix());
        shader.getUniform("viewMatrix").setUniform(getViewMatrix());
        shader.getUniform("textureSampler").setUniform(0);
        shader.getUniform("instanceData").setUniform(INSTANCE_DATA_UNIT);
        instanceData.bind(INSTANCE_DATA_UNIT);
        boolean blended = glIsEnabled(GL_BLEND);
        square.bind();
        // one call per run of neighbors in the sorted list that share an array and blend
        for (int from = 0, to; from < drawn.size(); from = to) {
            var effect = drawn.get(from).particle().effect;
            for (to = from + 1; to < drawn.size(); to++) {
                var next = drawn.get(to).particle().effect;
                if (next.getBlend() != effect.getBlend() || !next.getTextureArray().equals(effect.getTextureArray())) break;
            }
            setBlend(effect.getBlend());
            shader.getUniform("blendMode").setUniform(effect.getBlend().ordinal());
            shader.getUniform("firstInstance").setUniform(from);
            textures(effect.getTextureArray()).bind();
            square.drawInstanced(to - from);
        }
        glDepthMask(true);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        if (blended) glEnable(GL_BLEND);
        else glDisable(GL_BLEND);
        shader.unbind();
    }

    // Lists what this node draws, in order: solid, then see-through from back to front, then glowing
    private void collect() {
        drawn.clear();
        var view = getViewMatrix();
        var origin = getOrigin();
        for (var particle : ClientBase.getInstance().getParticleManager().getParticles()) {
            if (particle.size <= 0 || !draws(particle.effect.getBlend())) continue;
            float x = (float) (particle.position.x + particle.offset.x - origin.x()), y = (float) (particle.position.y + particle.offset.y - origin.y()), z = (float) (particle.position.z + particle.offset.z - origin.z());
            float depth = -(view.m02() * x + view.m12() * y + view.m22() * z + view.m32()); // the camera looks along -z
            if (depth > -particle.size) drawn.add(new Drawn(particle, depth)); // not behind the camera
        }
        drawn.sort(Comparator.comparing((Drawn d) -> d.particle().effect.getBlend())
                .thenComparingDouble(d -> d.particle().effect.getBlend() == Blend.ALPHA ? -d.depth() : 0)
                .thenComparingInt(d -> d.particle().effect.getTextureArray().hashCode()));
    }

    private void pack() {
        if (instances.capacity() < drawn.size() * INSTANCE_FLOATS) instances = floats(drawn.size() * INSTANCE_FLOATS * 2);
        instances.clear();
        var origin = getOrigin();
        for (var entry : drawn) {
            var particle = entry.particle();
            var tint = particle.getSprite().tint();
            var color = particle.color;
            light(particle, light);
            instances.put((float) (particle.position.x + particle.offset.x - origin.x())).put((float) (particle.position.y + particle.offset.y - origin.y()))
                    .put((float) (particle.position.z + particle.offset.z - origin.z())).put(particle.size);
            instances.put(color.x * tint.x()).put(color.y * tint.y()).put(color.z * tint.z()).put(color.w);
            instances.put(particle.getU()).put(particle.getV()).put(particle.effect.getPieceSize()).put(textures(particle.effect.getTextureArray()).getLayer(particle.getTexture()));
            instances.put(light.x).put(light.y).put(light.z).put(light.w);
            instances.put(particle.rotation).put(0).put(0).put(0);
        }
        instances.flip();
    }

    private static void setBlend(Blend blend) {
        // see-through particles are hidden by what is in front, but don't hide each other
        glDepthMask(blend == Blend.CUTOUT);
        if (blend == Blend.CUTOUT) {
            glDisable(GL_BLEND);
            return;
        }
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, blend == Blend.ADDITIVE ? GL_ONE : GL_ONE_MINUS_SRC_ALPHA);
    }

    private static TextureArray textures(Identifier array) {
        return ClientBase.getInstance().getTextureCache().getTextureArray(array);
    }

    // A direct buffer, as GL uploads need, in the platform's byte order
    private static FloatBuffer floats(int count) {
        return ByteBuffer.allocateDirect(count * Float.BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }
}
