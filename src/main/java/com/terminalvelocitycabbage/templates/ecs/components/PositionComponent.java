package com.terminalvelocitycabbage.templates.ecs.components;

import com.terminalvelocitycabbage.engine.ecs.SerializableComponent;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3fc;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Where an entity is in the world. Doubles, since floats get coarse far from the origin (steps of 1/64 at 131,072), which makes
 * slow movement stall and collisions miss
 */
public class PositionComponent implements SerializableComponent {

    Vector3d position;

    @Override
    public void parseComponentField(String field, String value) {
        String cleanedValue = value.replace("[", "").replace("]", "");
        String[] split = cleanedValue.split(",");
        for (int i = 0; i < split.length; i++) split[i] = split[i].trim();
        switch (field) {
            case "position" -> {
                if (split.length == 3) {
                    setPosition(Double.parseDouble(split[0]), Double.parseDouble(split[1]), Double.parseDouble(split[2]));
                }
            }
        }
    }

    @Override
    public void setDefaults() {
        position = new Vector3d();
    }

    @Override
    public void write(DataOutput out) throws IOException {
        out.writeDouble(position.x);
        out.writeDouble(position.y);
        out.writeDouble(position.z);
    }

    @Override
    public void read(DataInput in) throws IOException {
        var data = ByteBuffer.allocate(3 * Double.BYTES);
        in.readFully(data.array(), 0, 3 * Float.BYTES);
        try {
            in.readFully(data.array(), 3 * Float.BYTES, 3 * (Double.BYTES - Float.BYTES));
        } catch (EOFException e) {
            //Written before positions were doubles: three floats, and nothing after them
            setPosition(data.getFloat(), data.getFloat(), data.getFloat());
            return;
        }
        setPosition(data.getDouble(), data.getDouble(), data.getDouble());
    }

    public void setPosition(Vector3dc position) {
        this.position.set(position);
    }

    public void setPosition(double x, double y, double z) {
        this.position.set(x, y, z);
    }

    public Vector3d getPosition() {
        return position;
    }

    public void move(double x, double y, double z) {
        position.add(x, y, z);
    }

    public void move(Vector3fc moveBy) {
        position.add(moveBy);
    }
}
