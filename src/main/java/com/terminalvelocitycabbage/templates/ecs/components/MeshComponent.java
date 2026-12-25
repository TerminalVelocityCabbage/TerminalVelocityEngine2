package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.client.renderer.model.Mesh;
import com.terminalvelocitycabbage.engine.ecs.Component;

// The mesh an entity is drawn with, which others may share, so whatever made it cleans it up, not this
public class MeshComponent implements Component {

    Mesh mesh;

    @Override
    public void setDefaults() {
        this.mesh = null;
    }

    public Mesh getMesh() {
        return mesh;
    }

    public void setMesh(Mesh mesh) {
        this.mesh = mesh;
    }
}
