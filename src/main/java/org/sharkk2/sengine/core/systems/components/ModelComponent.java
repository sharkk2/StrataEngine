package org.sharkk2.sengine.core.systems.components;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.Bounds;
import org.sharkk2.sengine.core.classes.Component;
import org.sharkk2.sengine.core.classes.Material;
import org.sharkk2.sengine.core.classes.Texture;
import org.sharkk2.sengine.core.classes.enums.DrawMode;
import org.sharkk2.sengine.core.classes.enums.MaterialTexture;
import org.sharkk2.sengine.core.classes.enums.RenderMethod;
import org.sharkk2.sengine.core.systems.renderer.Renderer;
import org.w3c.dom.Text;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL43.*;

public class ModelComponent extends Component {
    public int vao = -1;
    public int vboVerts;
    public int vboNormals;
    public int vboUVs;
    public int ebo;
    public final int indexCount;
    public float[] vertices;
    public float[] normals;
    public float[] uvs;
    public int[] indices;
    private float[] triAabb;
    public static final int INSTANCE_FLOATS = 30;
    public static final int INSTANCE_STRIDE = INSTANCE_FLOATS * Float.BYTES;
    private static int instanceVbo = -1;
    public Material material = new Material();
    private DrawMode drawMode = DrawMode.TRIANGLES;
    private boolean castShadow = true;
    public final Bounds bounds = new Bounds();
    public static final int MAX_BONE_INFLUENCE = 4;
    public int vboBoneIds, vboBoneWeights;
    public int[] boneIds;
    public float[] boneWeights;
    private RenderMethod renderMethod = RenderMethod.RENDER_DEFERRED;
    public boolean rigged = false;
    public boolean frustumCulled = true;
    public boolean batchable = true;
    public int hash;
    private boolean hashDirty = true;
    private String batchID = "";
    private int lastMaterialHash;
    private GpuMesh mesh;
    private static final Map<float[], GpuMesh> gpuMeshes = new IdentityHashMap<>();
    private static long totalGpuBytes;

    private static class GpuMesh {
        final int vao, vboVerts, vboNormals, vboUVs, ebo, vboBoneIds, vboBoneWeights;
        final long bytes;
        int refs;
        GpuMesh(int vao, int v, int n, int uv, int ebo, int ids, int weights, long bytes) {
            this.vao = vao; this.vboVerts = v; this.vboNormals = n; this.vboUVs = uv;
            this.ebo = ebo; this.vboBoneIds = ids; this.vboBoneWeights = weights;
            this.bytes = bytes;
        }
    }

    public static long getTotalGpuBytes() {return totalGpuBytes;}

    public void setCastShadow(boolean v) {this.castShadow = v; hashDirty = true;}
    public boolean castsShadow() {return castShadow;}
    public void setDrawMode(DrawMode drawMode) {this.drawMode = drawMode; hashDirty = true;}
    public DrawMode getDrawMode() {return drawMode;}
    public void setRenderMethod(RenderMethod method) {this.renderMethod = method; hashDirty = true;}
    public RenderMethod getRenderMethod() {return renderMethod;}


    public ModelComponent(float[] vertices, float[] normals, float[] uvs, int[] indices) {
        this(vertices, normals, uvs, indices, null, null);
        this.rigged = false;
        load();
    }

    public ModelComponent(float[] vertices, float[] normals, float[] uvs, int[] indices, int[] boneIds, float[] boneWeights) {
        this.indexCount = indices.length;
        this.vertices = vertices;
        this.uvs = uvs;
        this.normals = normals;
        this.indices = indices;
        this.boneIds = boneIds;
        this.boneWeights = boneWeights;
        if (boneIds != null) this.rigged = true;
        load();
    }

    public void cleanup() {
        if (mesh == null) return;
        GpuMesh g = mesh;
        mesh = null;
        if (--g.refs > 0) return;
        gpuMeshes.remove(vertices);
        totalGpuBytes -= g.bytes;
        glDeleteBuffers(vboVerts);
        glDeleteBuffers(vboNormals);
        glDeleteBuffers(vboUVs);
        glDeleteBuffers(ebo);
        if (boneIds != null) glDeleteBuffers(vboBoneIds);
        if (boneWeights != null) glDeleteBuffers(vboBoneWeights);
        glDeleteVertexArrays(vao);

    }



    @Override
    protected void onObjectAttach() {}

    public void load() {
        cleanup();
        GpuMesh shared = gpuMeshes.get(vertices);
        if (shared != null) {
            vao = shared.vao; vboVerts = shared.vboVerts; vboNormals = shared.vboNormals;
            vboUVs = shared.vboUVs; ebo = shared.ebo;
            vboBoneIds = shared.vboBoneIds; vboBoneWeights = shared.vboBoneWeights;
        } else {
            long bytes = ((long) vertices.length + normals.length + uvs.length + indices.length) * 4;
            if (boneIds != null) bytes += (long) boneIds.length * 4;
            if (boneWeights != null) bytes += (long) boneWeights.length * 4;
            uploadBuffers();
            shared = new GpuMesh(vao, vboVerts, vboNormals, vboUVs, ebo, vboBoneIds, vboBoneWeights, bytes);
            gpuMeshes.put(vertices, shared);
            totalGpuBytes += bytes;

        }
        shared.refs++;
        mesh = shared;
        bounds.computeLocals(vertices);
        hashDirty = true;
        triAabb = null;
    }

    private void uploadBuffers() {
        vao = glGenVertexArrays();
        glBindVertexArray(vao);

        vboVerts = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboVerts);
        glBufferData(GL_ARRAY_BUFFER, vertices, GL_STATIC_DRAW);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 3 * Float.BYTES, 0);
        glEnableVertexAttribArray(0);

        vboUVs = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboUVs);
        glBufferData(GL_ARRAY_BUFFER, uvs, GL_STATIC_DRAW);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 2 * Float.BYTES, 0);
        glEnableVertexAttribArray(1);

        vboNormals = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, vboNormals);
        glBufferData(GL_ARRAY_BUFFER, normals, GL_STATIC_DRAW);
        glVertexAttribPointer(2, 3, GL_FLOAT, false, 3 * Float.BYTES, 0);
        glEnableVertexAttribArray(2);

        ebo = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ebo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);

        if (boneIds != null && boneWeights != null) {
            vboBoneIds = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, vboBoneIds);
            glBufferData(GL_ARRAY_BUFFER, boneIds, GL_STATIC_DRAW);
            glVertexAttribIPointer(3, 4, GL_INT, 4 * Integer.BYTES, 0);
            glEnableVertexAttribArray(3);

            vboBoneWeights = glGenBuffers();
            glBindBuffer(GL_ARRAY_BUFFER, vboBoneWeights);
            glBufferData(GL_ARRAY_BUFFER, boneWeights, GL_STATIC_DRAW);
            glVertexAttribPointer(4, 4, GL_FLOAT, false, 4 * Float.BYTES, 0);
            glEnableVertexAttribArray(4);
        }

        createInstanceVBO();
        glBindBuffer(GL_ARRAY_BUFFER, instanceVbo);
        for (int i = 0; i < 4; i++) {
            int loc = 5 + i;
            glEnableVertexAttribArray(loc);
            glVertexAttribPointer(loc, 4, GL_FLOAT, false, INSTANCE_STRIDE, (long) i * 4 * Float.BYTES);
            glVertexAttribDivisor(loc, 1);
        }
        // from now on our location is at 9
        glEnableVertexAttribArray(9); // albedo vector
        glVertexAttribPointer(9, 3, GL_FLOAT, false, INSTANCE_STRIDE, 16L * Float.BYTES);
        glVertexAttribDivisor(9, 1);

        glEnableVertexAttribArray(10); // emissive vector
        glVertexAttribPointer(10, 3, GL_FLOAT, false, INSTANCE_STRIDE, 19L * Float.BYTES);
        glVertexAttribDivisor(10, 1);

        glEnableVertexAttribArray(11); // emissive strength, roughness, metalness, opacity are as a .xyzw *in order* of a vec4
        glVertexAttribPointer(11, 4, GL_FLOAT, false, INSTANCE_STRIDE, 22L * Float.BYTES);
        glVertexAttribDivisor(11, 1);

        glEnableVertexAttribArray(12); // alpha cutout boolean + threshold as a .xy of a vec2
        glVertexAttribPointer(12, 2, GL_FLOAT, false, INSTANCE_STRIDE, 26L * Float.BYTES);
        glVertexAttribDivisor(12, 1);

        glEnableVertexAttribArray(13);
        glVertexAttribIPointer(13, 1, GL_INT, INSTANCE_STRIDE, 28L * Float.BYTES);
        glVertexAttribDivisor(13, 1);

        glEnableVertexAttribArray(14);
        glVertexAttribIPointer(14, 1, GL_UNSIGNED_INT, INSTANCE_STRIDE, 29 * Float.BYTES);
        glVertexAttribDivisor(14, 1);

        glBindVertexArray(0);
    }

    private void createInstanceVBO() {
        if (instanceVbo != -1) return;
        instanceVbo = glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, instanceVbo);
        glBufferData(GL_ARRAY_BUFFER, new float[INSTANCE_FLOATS], GL_DYNAMIC_DRAW);
    }

    @Override
    protected void onObjectDetach() {}

    @Override
    protected void onDestroy() {cleanup();}

    @Override
    protected void onUpdate() {
        bounds.update(owner.transform.calculateWorldMatrix());
    }


    @Override
    public Component copy() {
        ModelComponent copy = new ModelComponent(vertices, normals, uvs, indices, boneIds, boneWeights);
        copy.material = material.copy();
        copy.name = name + "_copy";
        copy.drawMode = drawMode;
        return copy;
    }


    @Override
    public int hashCode() {
        if (hashDirty) {
            int result = 1;
            result = 31 * result + vao;
            result = 31 * result + (drawMode != null ? drawMode.hashCode() : 0);
            result = 31 * result + (castShadow ? 1 : 0);
            result = 31 * result + (renderMethod != null ? renderMethod.hashCode() : 0);
            hash = result;
            hashDirty = false;
        }
        return hash;
    }

    public String getBatchID() {
        if (!batchable) return "";
        int mh = material.hash(false);
        if (!hashDirty && mh == lastMaterialHash && !batchID.isEmpty()) return batchID;
        lastMaterialHash = mh;
        batchID = hashCode() + ":" + mh;
        return batchID;
    }

    public static int getInstanceVbo() {return instanceVbo;}

    public float[] getTriangleBounds() {
        if (triAabb == null) buildTriangleBounds();
        return triAabb;
    }


    private void buildTriangleBounds() {
        int n = indices.length / 3;
        float[] t = new float[n * 6];
        for (int i = 0; i < n; i++) {
            float x0 = Float.MAX_VALUE, y0 = x0, z0 = x0, x1 = -Float.MAX_VALUE, y1 = x1, z1 = x1;
            for (int k = 0; k < 3; k++) {
                int v = indices[i * 3 + k] * 3;
                float x = vertices[v], y = vertices[v + 1], z = vertices[v + 2];
                x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
                x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
            }
            int o = i * 6;
            t[o] = x0; t[o + 1] = y0; t[o + 2] = z0;
            t[o + 3] = x1; t[o + 4] = y1; t[o + 5] = z1;
        }
        triAabb = t;
    }
}
