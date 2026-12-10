package com.terminalvelocitycabbage.engine.graph;

import com.terminalvelocitycabbage.engine.client.renderer.RenderGraph;
import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgram;
import com.terminalvelocitycabbage.engine.client.renderer.shader.ShaderProgramConfig;
import com.terminalvelocitycabbage.engine.client.scene.Scene;
import com.terminalvelocitycabbage.engine.client.window.WindowProperties;
import com.terminalvelocitycabbage.engine.util.HeterogeneousMap;

import static org.lwjgl.opengl.GL11.*;

/**
 * A node for an {@link RenderGraph}, specifically for executing code that draws to the screen.
 */
public abstract non-sealed class RenderNode implements GraphNode {

    boolean recompileShaders = false;
    final ShaderProgramConfig shaderProgramConfig;
    ShaderProgram shaderProgram;

    public RenderNode(ShaderProgramConfig shaderProgramConfig) {
        this.shaderProgramConfig = shaderProgramConfig;
    }

    public void init(RenderGraph renderGraph) {
        //Compile this shader program now that this renderer is ready to go (if needed)
        if (shaderProgram == null && shaderProgramConfig != null && !shaderProgramConfig.isEmpty()) {
            shaderProgram = ShaderProgram.of(shaderProgramConfig);
            recompileShaders = false;
        }
    }

    /**
     * DO NOT OVERRIDE THIS METHOD
     *
     * @param scene The scene that this stage is rendering
     * @param properties The properties of the currently rendered to window
     * @param renderConfig This render graphs render config
     * @param deltaTime The time since the last render operation
     */
    public void executeRenderStage(Scene scene, WindowProperties properties, HeterogeneousMap renderConfig, long deltaTime) {

        //Wipe the current shader program for re-compilation
        if (recompileShaders) {
            shaderProgram.cleanup();
            shaderProgram = ShaderProgram.of(shaderProgramConfig);
            recompileShaders = false;
        }

        execute(scene, properties, renderConfig, deltaTime);
    }

    /**
     * The method that should be overriden to assign logic to this stage in the render graph
     *
     * @param scene The scene that this stage is rendering
     * @param properties The properties of the currently rendered to window
     * @param renderConfig This render graphs render config
     * @param deltaTime The time since the last render operation
     */
    public abstract void execute(Scene scene, WindowProperties properties, HeterogeneousMap renderConfig, long deltaTime);

    /**
     * Marks the shaders of this node to be recompiled at the start of the next render stage
     */
    public void recompileShaders() {
        recompileShaders = true;
    }

    /**
     * Draws polygons as outlines (or back to filled) for everything rendered after this call, e.g. to inspect meshes.
     * Polygon mode is global GL state, so set it back to filled before the node returns
     * @param wireframe true for outlines, false for filled
     */
    protected static void setWireframe(boolean wireframe) {
        glPolygonMode(GL_FRONT_AND_BACK, wireframe ? GL_LINE : GL_FILL);
    }

    /**
     * @return The currently compiled shader program of this node
     */
    public ShaderProgram getShaderProgram() {
        return shaderProgram;
    }

    /**
     * @return The current shader program config of this node
     */
    public ShaderProgramConfig getShaderProgramConfig() {
        return shaderProgramConfig;
    }
}
