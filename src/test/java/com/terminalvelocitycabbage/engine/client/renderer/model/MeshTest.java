package com.terminalvelocitycabbage.engine.client.renderer.model;

import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexAttribute;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexFormat;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// CPU-side behaviour only; init/render need a GL context
public class MeshTest {

    private static final VertexFormat FORMAT = VertexFormat.builder()
            .addElement(VertexAttribute.XYZ_POSITION)
            .addElement(VertexAttribute.UV)
            .build();

    private static Mesh triangle(float x) {
        return new Mesh(FORMAT, new Vertex[] {
                new Vertex(FORMAT).setXYZPosition(x, 0, 0).setUV(0, 0),
                new Vertex(FORMAT).setXYZPosition(x, 1, 0).setUV(0, 1),
                new Vertex(FORMAT).setXYZPosition(x, 0, 1).setUV(1, 0)
        }, new int[] {0, 1, 2});
    }

    @Test
    void vertexArrayMatchesInterleavedData() {
        var fromData = new Mesh(FORMAT, new float[] {2, 0, 0, 0, 0, 2, 1, 0, 0, 1, 2, 0, 1, 1, 0}, new int[] {0, 1, 2});
        assertArrayEquals(fromData.getVertexData(), triangle(2).getVertexData());
        assertEquals(3, fromData.getNumVertices());
        assertEquals(3, fromData.getNumIndices());
    }

    @Test
    void mergeOffsetsIndicesAndConcatenatesData() {
        var merged = Mesh.of(List.of(triangle(0), triangle(5)));
        assertEquals(6, merged.getNumVertices());
        assertEquals(6, merged.getNumIndices());
        assertEquals(5, merged.getVertexData()[3 * 5]); // x of the first vertex of the second mesh
    }

    @Test
    void packedDataCountsVerticesByStride() {
        var packedNormal = new VertexAttribute("packed_normal", "normal", "vec4", 4, VertexAttribute.Type.INT_2_10_10_10, true, false);
        var format = VertexFormat.builder().addElement(VertexAttribute.XYZ_POSITION).addElement(packedNormal).build();
        var data = ByteBuffer.allocateDirect(3 * format.getStride()).order(ByteOrder.nativeOrder());
        var mesh = new Mesh(format, data, new int[] {0, 1, 2});
        assertEquals(3, mesh.getNumVertices());
        assertEquals(3, mesh.getNumIndices());
    }

    @Test
    void copyIsIndependent() {
        var source = triangle(0);
        var copy = new Mesh(source);
        copy.getVertexData()[0] = 9; // getVertexData hands out a copy, so neither mesh changes
        assertArrayEquals(source.getVertexData(), copy.getVertexData());
    }
}
