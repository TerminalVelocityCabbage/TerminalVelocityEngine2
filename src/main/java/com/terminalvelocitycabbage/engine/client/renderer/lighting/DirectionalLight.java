package com.terminalvelocitycabbage.engine.client.renderer.lighting;

import com.terminalvelocitycabbage.engine.util.Color;
import org.joml.Vector3f;

public class DirectionalLight implements Cloneable {

    Vector3f direction;
    Color color;
    float intensity;

    public DirectionalLight(Vector3f direction, Color color, float intensity) {
        this.direction = direction.normalize();
        this.color = color;
        this.intensity = intensity;
    }

    public Vector3f getDirection() {
        return direction;
    }

    public DirectionalLight setDirection(Vector3f direction) {
        this.direction = direction;
        return this;
    }

    public Color getColor() {
        return color;
    }

    public DirectionalLight setColor(Color color) {
        this.color = color;
        return this;
    }

    public float getIntensity() {
        return intensity;
    }

    public DirectionalLight setIntensity(float intensity) {
        this.intensity = intensity;
        return this;
    }

    @Override
    public DirectionalLight clone() {
        return new DirectionalLight(new Vector3f(direction), new Color(color.r(), color.g(), color.b(), color.a()), intensity);
    }
}
