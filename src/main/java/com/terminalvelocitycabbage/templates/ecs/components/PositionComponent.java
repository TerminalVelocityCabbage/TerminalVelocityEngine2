package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.ecs.SerializableComponent;
import org.joml.Vector3f;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

public class PositionComponent implements SerializableComponent {

    Vector3f position;

    @Override
    public void parseComponentField(String field, String value) {
        String cleanedValue = value.replace("[", "").replace("]", "");
        String[] split = cleanedValue.split(",");
        for (int i = 0; i < split.length; i++) split[i] = split[i].trim();
        switch (field) {
            case "position" -> {
                if (split.length == 3) {
                    setPosition(Float.parseFloat(split[0]), Float.parseFloat(split[1]), Float.parseFloat(split[2]));
                }
            }
        }
    }

    @Override
    public void setDefaults() {
        position = new Vector3f(0, 0, 0);
    }

    @Override
    public void write(DataOutput out) throws IOException {
        out.writeFloat(position.x);
        out.writeFloat(position.y);
        out.writeFloat(position.z);
    }

    @Override
    public void read(DataInput in) throws IOException {
        setPosition(in.readFloat(), in.readFloat(), in.readFloat());
    }

    public void setPosition(Vector3f position) {
        this.position = position;
    }

    public void setPosition(float x, float y, float z) {
        this.position.set(x, y, z);
    }

    public Vector3f getPosition() {
        return position;
    }

    public void move(float x, float y, float z) {
        position.add(x, y, z);
    }

    public void move(Vector3f moveBy) {
        position.add(moveBy);
    }
}
