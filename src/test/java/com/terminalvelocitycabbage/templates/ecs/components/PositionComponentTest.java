package com.terminalvelocitycabbage.templates.ecs.components;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PositionComponentTest {

    private static Vector3d read(ByteArrayOutputStream bytes) throws IOException {
        var component = new PositionComponent();
        component.setDefaults();
        component.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        return component.getPosition();
    }

    @Test
    void keepsPrecisionFarFromTheOrigin() throws IOException {
        var component = new PositionComponent();
        component.setDefaults();
        component.setPosition(10_000_000.001, -64.5, -10_000_000.001);
        var bytes = new ByteArrayOutputStream();
        component.write(new DataOutputStream(bytes));

        assertEquals(new Vector3d(10_000_000.001, -64.5, -10_000_000.001), read(bytes));
    }

    @Test
    void readsPositionsWrittenAsFloats() throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeFloat(1.5f);
        out.writeFloat(-2.25f);
        out.writeFloat(300);

        assertEquals(new Vector3d(1.5, -2.25, 300), read(bytes));
    }
}
