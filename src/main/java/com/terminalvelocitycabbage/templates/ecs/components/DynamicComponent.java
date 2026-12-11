package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.ecs.Component;

/**
 * Marks an entity as moved by physics, such as gravity from the
 * {@link com.terminalvelocitycabbage.templates.ecs.systems.GravitySystem}
 */
public class DynamicComponent implements Component {

    float gravityScale; //Multiplies the gravity this entity receives, 0 to float

    @Override
    public void parseComponentField(String field, String value) {
        if (field.equals("gravity_scale")) setGravityScale(Float.parseFloat(value.trim()));
    }

    @Override
    public void setDefaults() {
        gravityScale = 1;
    }

    public float getGravityScale() {
        return gravityScale;
    }

    public DynamicComponent setGravityScale(float gravityScale) {
        this.gravityScale = gravityScale;
        return this;
    }
}
