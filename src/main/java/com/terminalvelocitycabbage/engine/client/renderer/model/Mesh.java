package com.terminalvelocitycabbage.engine.client.renderer.model;

import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexAttribute;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexFormat;
import com.terminalvelocitycabbage.engine.client.renderer.elements.VertexPacking;
import com.terminalvelocitycabbage.engine.client.renderer.materials.Atlas;
import com.terminalvelocitycabbage.engine.debug.Log;
import com.terminalvelocitycabbage.engine.registry.Identifier;
import org.joml.Vector2f;
import org.lwjgl.system.MemoryUtil;

import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL31.glDrawElementsInstanced;

public class Mesh {

    //Interleaved vertex data, format.getNumComponents() floats per vertex in the format's attribute order
    private float[] data;
    //Or, for formats that store other types, the vertices' bytes as uploaded; only one of the two is set
    private ByteBuffer packedData;
    private int[] indices;
    //Kept apart from the arrays so rendering still works once they are released
    private final int numVertices;
    private final int numIndices;
    VertexFormat format;
    private int vaoId;
    private int vboId;
    private int eboId;
    boolean initialized = false;
    private boolean releaseDataOnInit = false;

    public Mesh(VertexFormat format, Vertex[] vertices, int[] indices) {
        this(format, flatten(format, vertices), indices);
    }

    /**
     * @param format The format of the vertex data
     * @param data Interleaved vertex data, {@link VertexFormat#getNumComponents()} floats per vertex in the format's attribute order
     * @param indices Triangle indices into the vertices
     */
    public Mesh(VertexFormat format, float[] data, int[] indices) {
        if (!format.isFloats()) Log.crash("Vertex data given as floats for a format that stores other types, give it as bytes instead: " + format);
        if (data.length % format.getNumComponents() != 0) Log.crash("Vertex data does not match specified mesh format");
        this.format = format;
        this.data = data;
        this.indices = indices;
        this.numVertices = data.length / format.getNumComponents();
        this.numIndices = indices.length;
    }

    /**
     * A mesh of vertex data in any format, packed types included (see {@link VertexPacking}). It is uploaded as it is, so it can
     * be written straight into a buffer on another thread with no further copy here. Such a mesh can't be copied, merged or
     * have its data read or transformed, which need float data.
     *
     * @param format The format of the vertex data
     * @param data Each vertex's {@link VertexFormat#getStride()} bytes back to back in the format's attribute order, from the
     *             buffer's position to its limit: a direct buffer in native byte order. The mesh owns it from here
     * @param indices Triangle indices into the vertices
     */
    public Mesh(VertexFormat format, ByteBuffer data, int[] indices) {
        if (!data.isDirect()) Log.crash("Vertex data must be in a direct buffer, to upload without a copy");
        if (data.remaining() % format.getStride() != 0) Log.crash("Vertex data does not match specified mesh format: " + data.remaining() + " bytes isn't a whole number of " + format.getStride() + " byte vertices");
        this.format = format;
        this.packedData = data;
        this.indices = indices;
        this.numVertices = data.remaining() / format.getStride();
        this.numIndices = indices.length;
    }

    public Mesh(VertexFormat format, DataMesh dataMesh) {
        this(format, dataMesh.getVertices(format), dataMesh.getIndices());
    }

    public Mesh(Mesh mesh) {
        this(mesh.format, mesh.requireData().clone(), mesh.indices.clone());
    }

    //Make sure that all vertices have enough values for the specified format, then lay them out back to back
    private static float[] flatten(VertexFormat format, Vertex[] vertices) {
        int components = format.getNumComponents();
        float[] data = new float[vertices.length * components];
        for (int i = 0; i < vertices.length; i++) {
            if (vertices[i].getData().length != components) Log.crash("Vertex data does not match specified mesh format");
            System.arraycopy(vertices[i].getData(), 0, data, i * components, components);
        }
        return data;
    }

    public static Mesh of(List<Mesh> meshes) {

        //Verify all meshes have the same vertex format before merging data
        VertexFormat format1 = null;
        //While we're at it track data and index counts for later use IF it makes it past this point
        int dataCount = 0;
        int indicesCount = 0;
        for (Mesh mesh : meshes) {
            if (format1 != null) {
                if (format1 != mesh.getFormat()) {
                    Log.crash("Tried to construct a mesh with mismatched formats: " + format1 + ", " + mesh.getFormat());
                }
            }
            dataCount += mesh.requireData().length;
            indicesCount += mesh.getNumIndices();
            format1 = mesh.getFormat();
        }

        //Combine all vertex data and index data
        float[] data = new float[dataCount];
        int[] indices = new int[indicesCount];
        int dataIndex = 0;
        int meshIndex = 0;
        int indexOffset = 0;
        for (Mesh mesh : meshes) {
            for (int index : mesh.indices) {
                indices[meshIndex] = index + indexOffset;
                meshIndex++;
            }
            System.arraycopy(mesh.data, 0, data, dataIndex, mesh.data.length);
            dataIndex += mesh.data.length;
            indexOffset += mesh.getNumVertices();
        }

        return new Mesh(format1, data, indices);
    }

    /**
     * Frees this mesh's CPU-side vertex and index data once {@link #init()} has uploaded it, for meshes that are only rendered
     * afterwards. Copying, merging, reading or transforming the data after that point is an error.
     * @return This mesh
     */
    public Mesh releaseDataOnInit() {
        releaseDataOnInit = true;
        return this;
    }

    /**
     * Initializes this mesh to be rendered. Only needs to be called once
     */
    public void init() {

        //Just in case it makes it to this point (it shouldn't)
        if (numVertices == 0) {
            Log.error("Tried to initialize an empty mesh.");
            return;
        }

        vaoId = glGenVertexArrays();
        glBindVertexArray(vaoId);

        //Upload the interleaved vertex data as one buffer
        vboId = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        if (packedData != null) {
            glBufferData(GL_ARRAY_BUFFER, packedData, GL_STATIC_DRAW);
            packedData = null; //nothing reads packed data on the CPU, so the GPU's copy is the only one kept
        } else {
            FloatBuffer dataBuffer = MemoryUtil.memAllocFloat(data.length);
            try {
                dataBuffer.put(0, data);
                glBufferData(GL_ARRAY_BUFFER, dataBuffer, GL_STATIC_DRAW);
            } finally {
                MemoryUtil.memFree(dataBuffer);
            }
        }

        //Point each attribute at its slice of every vertex, read as the type it is stored as
        int attributeIndex = 0;
        for (VertexAttribute attribute : format.getAttributes()) {
            glEnableVertexAttribArray(attributeIndex);
            int glType = attribute.getType().getGlType();
            long offset = format.getByteOffset(attribute);
            if (attribute.isInteger()) glVertexAttribIPointer(attributeIndex, attribute.getNumComponents(), glType, format.getStride(), offset);
            else glVertexAttribPointer(attributeIndex, attribute.getNumComponents(), glType, attribute.isNormalized(), format.getStride(), offset);
            attributeIndex++;
        }

        //Create the index buffer for mesh rendering
        eboId = glGenBuffers();
        IntBuffer indicesBuffer = MemoryUtil.memAllocInt(indices.length);
        try {
            indicesBuffer.put(0, indices);
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, eboId);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, indicesBuffer, GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(indicesBuffer);
        }

        //Bind all buffers
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glBindVertexArray(0);

        //The GPU holds its own copy now
        if (releaseDataOnInit) {
            data = null;
            indices = null;
        }

        //Mark this mesh as initialized, so we don't have to do this twice
        initialized = true;
    }

    /**
     * Renders this mesh
     */
    public void render() {
        if (numVertices == 0) return;
        bind();
        draw();
    }

    /**
     * Binds this mesh's VAO for rendering
     */
    public void bind() {
        if (numVertices == 0) return;
        if (!isInitialized()) init();
        glBindVertexArray(getVaoId());
    }

    /**
     * Draws this mesh without binding the VAO.
     * Use this if the VAO is already bound.
     */
    public void draw() {
        if (numVertices == 0) return;
        if (!isInitialized()) init();
        glDrawElements(GL_TRIANGLES, getNumIndices(), GL_UNSIGNED_INT, 0);
    }

    /**
     * Draws this mesh count times in one call, without binding the VAO. Shaders tell the copies apart by gl_InstanceID
     * @param count How many copies to draw
     */
    public void drawInstanced(int count) {
        if (numVertices == 0 || count <= 0) return;
        if (!isInitialized()) init();
        glDrawElementsInstanced(GL_TRIANGLES, getNumIndices(), GL_UNSIGNED_INT, 0, count);
    }

    //The vertex data, or a crash if it was released after upload
    private float[] requireData() {
        if (data == null && !format.isFloats()) Log.crash("Tried to use the float data of a mesh whose format stores other types");
        if (data == null) Log.crash("Tried to use the data of a mesh that released it after init");
        return data;
    }

    public float[] getVertexData() {
        return requireData().clone();
    }

    /**
     * cleans up all the buffers and releases them
     */
    public void cleanup() {
        glDeleteBuffers(vboId);
        glDeleteBuffers(eboId);
        glDeleteVertexArrays(getVaoId());
    }

    /**
     * @return The number of vertices that this mesh has
     */
    public int getNumVertices() {
        return numVertices;
    }

    /**
     * @return The length of the index array
     */
    public int getNumIndices() {
        return numIndices;
    }

    /**
     * @return The opengl id given to this mesh
     */
    public final int getVaoId() {
        return vaoId;
    }

    /**
     * @return whether this mesh has been initialized
     */
    public boolean isInitialized() {
        return initialized;
    }

    /**
     * @return The vertex format of this mesh
     */
    public VertexFormat getFormat() {
        return format;
    }

    /**
     * Transforms this mesh's current UVS from a single texture UV to an atlas UV
     * @param atlas The atlas that the UVs need to be transformed from
     * @param textureIdentifier The texture that the UVs were originally intended for
     */
    public void transformUVsByAtlas(Atlas atlas, Identifier textureIdentifier) {
        int components = format.getNumComponents();
        int uv = format.getOffset(VertexAttribute.UV);
        float[] data = requireData();
        for (int i = uv; i < data.length; i += components) {
            var newUV = atlas.getTextureUVFromModelUV(textureIdentifier, new Vector2f(data[i], data[i + 1]));
            data[i] = newUV.x;
            data[i + 1] = newUV.y;
        }
    }

    public void dumpAsObj() {
        try (PrintStream stream = new PrintStream(new FileOutputStream("./dump.obj"))) {

            int stride = this.format.getNumComponents();
            float[] vertex = requireData();
            int[] index = indices;

            int pos = this.format.getOffset(VertexAttribute.XYZ_POSITION);
            int uv = this.format.getOffset(VertexAttribute.UV);
            int normal = this.format.getOffset(VertexAttribute.XYZ_NORMAL);

            for (int i = 0; i < vertex.length; i += stride) {
                stream.println("v " + vertex[i+pos] + " " + vertex[i+pos+1] + " " + vertex[i+pos+2]);
                if(uv != -1) {
                    stream.println("vt " + vertex[i+uv] + " " + vertex[i+uv+1]);
                }
                if(normal != -1) {
                    stream.println("vn " + vertex[i+normal] + " " + vertex[i+normal+1] + " " + vertex[i+normal+2]);
                }
            }

            for (int i = 0; i < index.length; i+=3) {
                stream.println("f " + (index[i]+1) + " " + (index[i+1]+1) + " " + (index[i+2]+1));
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }
    }
}
