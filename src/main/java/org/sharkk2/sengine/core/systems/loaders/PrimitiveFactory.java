package org.sharkk2.sengine.core.systems.loaders;

import org.sharkk2.sengine.core.classes.enums.DrawMode;
import org.sharkk2.sengine.core.systems.components.ModelComponent;

public class PrimitiveFactory {
    PrimitiveFactory() {}

    public ModelComponent cube() {
        float[] vertices = {
                -0.5f, -0.5f,  0.5f,
                0.5f, -0.5f,  0.5f,
                0.5f,  0.5f,  0.5f,
                -0.5f,  0.5f,  0.5f,
                -0.5f, -0.5f, -0.5f,
                0.5f, -0.5f, -0.5f,
                0.5f,  0.5f, -0.5f,
                -0.5f,  0.5f, -0.5f,
                -0.5f, -0.5f, -0.5f,
                -0.5f, -0.5f,  0.5f,
                -0.5f,  0.5f,  0.5f,
                -0.5f,  0.5f, -0.5f,
                0.5f, -0.5f,  0.5f,
                0.5f, -0.5f, -0.5f,
                0.5f,  0.5f, -0.5f,
                0.5f,  0.5f,  0.5f,
                -0.5f,  0.5f,  0.5f,
                0.5f,  0.5f,  0.5f,
                0.5f,  0.5f, -0.5f,
                -0.5f,  0.5f, -0.5f,
                -0.5f, -0.5f, -0.5f,
                0.5f, -0.5f, -0.5f,
                0.5f, -0.5f,  0.5f,
                -0.5f, -0.5f,  0.5f,
        };

        float[] normals = {
                0, 0, 1,   0, 0, 1,   0, 0, 1,   0, 0, 1,
                0, 0, -1,  0, 0, -1,  0, 0, -1,  0, 0, -1,
                -1, 0, 0,  -1, 0, 0,  -1, 0, 0,  -1, 0, 0,
                1, 0, 0,   1, 0, 0,   1, 0, 0,   1, 0, 0,
                0, 1, 0,   0, 1, 0,   0, 1, 0,   0, 1, 0,
                0, -1, 0,  0, -1, 0,  0, -1, 0,  0, -1, 0,
        };

        float[] uvs = {
                0, 0,  1, 0,  1, 1,  0, 1,
                1, 0,  0, 0,  0, 1,  1, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 0,  1, 0,  1, 1,  0, 1,
                0, 1,  1, 1,  1, 0,  0, 0,
        };

        int[] indices = {
                0, 1, 2,    2, 3, 0,      // Front
                4, 5, 6,    6, 7, 4,      // Back
                8, 9, 10,   10, 11, 8,    // Left
                12, 13, 14, 14, 15, 12,   // Right
                16, 17, 18, 18, 19, 16,   // Top
                20, 21, 22, 22, 23, 20,   // Bottom
        };

        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent triangle() {
        float[] vertices = {-0.5f, -0.5f, 0, 0.5f, -0.5f, 0, 0, 0.5f, 0};

        float[] normals = {
                0, 0, 1,
                0, 0, 1,
                0, 0, 1,
        };

        float[] uvs = {0, 0, 1, 0, 0.5f, 1};
        int[] indices = {0, 1, 2};
        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent plane() {
        float[] vertices = {-0.5f, -0.5f, 0, 0.5f, -0.5f, 0, 0.5f, 0.5f, 0, -0.5f, 0.5f, 0};

        float[] normals = {
                0, 0, 1,
                0, 0, 1,
                0, 0, 1,
                0, 0, 1,
        };

        float[] uvs = {0, 0, 1, 0, 1, 1, 0, 1};
        int[] indices = {0, 1, 2, 2, 3, 0};
        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent sphere(int stacks, int slices) {
        int vCount = (stacks + 1) * (slices + 1);
        float[] vertices = new float[vCount * 3];
        float[] normals = new float[vCount * 3];
        float[] uvs = new float[vCount * 2];
        int[] indices = new int[stacks * slices * 6];

        for (int stack = 0; stack <= stacks; stack++) {
            float phi = (float) (Math.PI * stack / stacks);
            float sinPhi = (float) Math.sin(phi);
            float cosPhi = (float) Math.cos(phi);
            for (int slice = 0; slice <= slices; slice++) {
                float theta = (float) (2 * Math.PI * slice / slices);
                float sinTheta = (float) Math.sin(theta);
                float cosTheta = (float) Math.cos(theta);

                int i = stack * (slices + 1) + slice;
                float nx = cosTheta * sinPhi;
                float ny = cosPhi;
                float nz = sinTheta * sinPhi;

                vertices[i * 3] = nx * 0.5f;
                vertices[i * 3 + 1] = ny * 0.5f;
                vertices[i * 3 + 2] = nz * 0.5f;

                normals[i * 3] = nx;
                normals[i * 3 + 1] = ny;
                normals[i * 3 + 2] = nz;

                uvs[i * 2] = (float) slice / slices;
                uvs[i * 2 + 1] = (float) stack / stacks;
            }
        }

        int idx = 0;
        for (int stack = 0; stack < stacks; stack++) {
            for (int slice = 0; slice < slices; slice++) {
                int tl = stack * (slices + 1) + slice;
                int tr = tl + 1;
                int bl = tl + (slices + 1);
                int br = bl + 1;

                indices[idx++] = tl;
                indices[idx++] = bl;
                indices[idx++] = tr;
                indices[idx++] = tr;
                indices[idx++] = bl;
                indices[idx++] = br;
            }
        }

        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent cylinder(int slices, boolean capped) {
        int ringVerts = slices + 1;
        int sideVerts = ringVerts * 2;
        int capVerts = capped ? (slices + 1) * 2 : 0;
        float[] vertices = new float[(sideVerts + capVerts) * 3];
        float[] normals = new float[(sideVerts + capVerts) * 3];
        float[] uvs = new float[(sideVerts + capVerts) * 2];

        // Side vertices — bottom ring then top ring
        for (int i = 0; i <= slices; i++) {
            float theta = (float) (2 * Math.PI * i / slices);
            float x = (float) Math.cos(theta) * 0.5f;
            float z = (float) Math.sin(theta) * 0.5f;
            float nx = (float) Math.cos(theta);
            float nz = (float) Math.sin(theta);
            float u = (float) i / slices;

            int bot = i;
            int top = i + ringVerts;

            vertices[bot * 3] = x;
            vertices[bot * 3 + 1] = -0.5f;
            vertices[bot * 3 + 2] = z;
            normals[bot * 3] = nx;
            normals[bot * 3 + 1] = 0;
            normals[bot * 3 + 2] = nz;
            uvs[bot * 2] = u;
            uvs[bot * 2 + 1] = 0;

            vertices[top * 3] = x;
            vertices[top * 3 + 1] = 0.5f;
            vertices[top * 3 + 2] = z;
            normals[top * 3] = nx;
            normals[top * 3 + 1] = 0;
            normals[top * 3 + 2] = nz;
            uvs[top * 2] = u;
            uvs[top * 2 + 1] = 1;
        }

        int sideIndexCount = slices * 6;
        int capIndexCount = capped ? slices * 3 * 2 : 0;
        int[] indices = new int[sideIndexCount + capIndexCount];
        int idx = 0;

        for (int i = 0; i < slices; i++) {
            int bot = i;
            int top = i + ringVerts;

            indices[idx++] = bot;
            indices[idx++] = bot + 1;
            indices[idx++] = top;
            indices[idx++] = top;
            indices[idx++] = bot + 1;
            indices[idx++] = top + 1;
        }

        if (capped) {
            int base = sideVerts;

            for (int cap = 0; cap < 2; cap++) {
                float y = cap == 0 ? -0.5f : 0.5f;
                float ny = cap == 0 ? -1 : 1;
                int centerIdx = base + cap * (slices + 1);
                int fanBase = centerIdx + 1;

                vertices[centerIdx * 3] = 0;
                vertices[centerIdx * 3 + 1] = y;
                vertices[centerIdx * 3 + 2] = 0;
                normals[centerIdx * 3] = 0;
                normals[centerIdx * 3 + 1] = ny;
                normals[centerIdx * 3 + 2] = 0;
                uvs[centerIdx * 2] = 0.5f;
                uvs[centerIdx * 2 + 1] = 0.5f;

                for (int i = 0; i < slices; i++) {
                    float theta = (float) (2 * Math.PI * i / slices);
                    int vi = fanBase + i;

                    vertices[vi * 3] = (float) Math.cos(theta) * 0.5f;
                    vertices[vi * 3 + 1] = y;
                    vertices[vi * 3 + 2] = (float) Math.sin(theta) * 0.5f;

                    normals[vi * 3] = 0;
                    normals[vi * 3 + 1] = ny;
                    normals[vi * 3 + 2] = 0;

                    uvs[vi * 2] = (float) Math.cos(theta) * 0.5f + 0.5f;
                    uvs[vi * 2 + 1] = (float) Math.sin(theta) * 0.5f + 0.5f;

                    int next = fanBase + (i + 1) % slices;
                    if (cap == 0) {
                        indices[idx++] = centerIdx;
                        indices[idx++] = next;
                        indices[idx++] = vi;
                    } else {
                        indices[idx++] = centerIdx;
                        indices[idx++] = vi;
                        indices[idx++] = next;
                    }
                }
            }
        }

        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent wireframeBox() {
        float[] vertices = {
                -0.5f, -0.5f, -0.5f, // 0
                0.5f, -0.5f, -0.5f, // 1
                0.5f,  0.5f, -0.5f, // 2
                -0.5f,  0.5f, -0.5f, // 3
                -0.5f, -0.5f,  0.5f, // 4
                0.5f, -0.5f,  0.5f, // 5
                0.5f,  0.5f,  0.5f, // 6
                -0.5f,  0.5f,  0.5f, // 7
        };

        float[] normals = new float[8 * 3];
        float[] uvs = new float[8 * 2];

        int[] indices = {
                0, 1,  1, 2,  2, 3,  3, 0, // bottom face edges
                4, 5,  5, 6,  6, 7,  7, 4, // top face edges
                0, 4,  1, 5,  2, 6,  3, 7, // vertical edges
        };

        ModelComponent box = new ModelComponent(vertices, normals, uvs, indices);
        box.setDrawMode(DrawMode.LINES);
        box.material.enabled = false;
        return box;
    }

    public ModelComponent line() {
        float[] vertices = {
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 1.0f
        };

        float[] normals = new float[2 * 3];
        float[] uvs = new float[2 * 2];

        int[] indices = {
                0, 1 // Single edge line
        };

        ModelComponent line = new ModelComponent(vertices, normals, uvs, indices);
        line.setDrawMode(DrawMode.LINES);
        line.material.enabled = false;
        return line;
    }

    public ModelComponent cone(int slices, boolean capped) {
        int sideVerts = (slices + 1) * 2; // bottom ring + apex ring (one apex per slice for correct normals)
        int capVerts = capped ? slices + 1 : 0;
        float[] vertices = new float[(sideVerts + capVerts) * 3];
        float[] normals = new float[(sideVerts + capVerts) * 3];
        float[] uvs = new float[(sideVerts + capVerts) * 2];

        float normalY = 0.5f;
        float normalLen = (float) Math.sqrt(1.0f + normalY * normalY); // sqrt(cos²+sin²+0.5²) simplifies per-slice

        for (int i = 0; i <= slices; i++) {
            float theta = (float) (2 * Math.PI * i / slices);
            float cosT = (float) Math.cos(theta);
            float sinT = (float) Math.sin(theta);
            float u = (float) i / slices;

            // Side: bottom ring vertex
            int bot = i;
            vertices[bot * 3] = cosT * 0.5f;
            vertices[bot * 3 + 1] = -0.5f;
            vertices[bot * 3 + 2] = sinT * 0.5f;
            float nx = cosT / normalLen;
            float nz = sinT / normalLen;
            float ny = normalY / normalLen;
            normals[bot * 3] = nx;
            normals[bot * 3 + 1] = ny;
            normals[bot * 3 + 2] = nz;
            uvs[bot * 2] = u;
            uvs[bot * 2 + 1] = 0;

            int top = i + (slices + 1);
            vertices[top * 3] = 0;
            vertices[top * 3 + 1] = 0.5f;
            vertices[top * 3 + 2] = 0;
            normals[top * 3] = nx;
            normals[top * 3 + 1] = ny;
            normals[top * 3 + 2] = nz;
            uvs[top * 2] = u + 0.5f / slices;
            uvs[top * 2 + 1] = 1;
        }

        int sideIndexCount = slices * 3;
        int capIndexCount = capped ? slices * 3 : 0;
        int[] indices = new int[sideIndexCount + capIndexCount];
        int idx = 0;

        for (int i = 0; i < slices; i++) {
            int bot = i;
            int botNext = i + 1;
            int top = i + (slices + 1);

            indices[idx++] = bot;
            indices[idx++] = botNext;
            indices[idx++] = top;
        }

        if (capped) {
            int base = sideVerts;
            int centerIdx = base;

            vertices[centerIdx * 3] = 0;
            vertices[centerIdx * 3 + 1] = -0.5f;
            vertices[centerIdx * 3 + 2] = 0;
            normals[centerIdx * 3] = 0;
            normals[centerIdx * 3 + 1] = -1;
            normals[centerIdx * 3 + 2] = 0;
            uvs[centerIdx * 2] = 0.5f;
            uvs[centerIdx * 2 + 1] = 0.5f;

            for (int i = 0; i < slices; i++) {
                float theta = (float) (2 * Math.PI * i / slices);
                int vi = base + 1 + i;

                vertices[vi * 3] = (float) Math.cos(theta) * 0.5f;
                vertices[vi * 3 + 1] = -0.5f;
                vertices[vi * 3 + 2] = (float) Math.sin(theta) * 0.5f;

                normals[vi * 3] = 0;
                normals[vi * 3 + 1] = -1;
                normals[vi * 3 + 2] = 0;

                uvs[vi * 2] = (float) Math.cos(theta) * 0.5f + 0.5f;
                uvs[vi * 2 + 1] = (float) Math.sin(theta) * 0.5f + 0.5f;

                int next = base + 1 + (i + 1) % slices;
                indices[idx++] = centerIdx;
                indices[idx++] = next;
                indices[idx++] = vi;
            }
        }

        return new ModelComponent(vertices, normals, uvs, indices);
    }

    public ModelComponent grid(int divisions) {
        int lineVerts = divisions + 1;
        int vCount = lineVerts * lineVerts;
        float[] vertices = new float[vCount * 3];
        float[] normals = new float[vCount * 3];
        float[] uvs = new float[vCount * 2];
        for (int row = 0; row <= divisions; row++) {
            float v = (float) row / divisions;
            float z = v - 0.5f;
            for (int col = 0; col <= divisions; col++) {
                float u = (float) col / divisions;
                float x = u - 0.5f;
                int i = row * lineVerts + col;

                vertices[i * 3] = x;
                vertices[i * 3 + 1] = 0;
                vertices[i * 3 + 2] = z;

                normals[i * 3] = 0;
                normals[i * 3 + 1] = 1;
                normals[i * 3 + 2] = 0;

                uvs[i * 2] = u;
                uvs[i * 2 + 1] = v;
            }
        }

        int horizontalSegments = divisions * lineVerts;
        int verticalSegments = divisions * lineVerts;
        int[] indices = new int[(horizontalSegments + verticalSegments) * 2];
        int idx = 0;

        for (int row = 0; row < lineVerts; row++) {
            for (int col = 0; col < divisions; col++) {
                int start = row * lineVerts + col;
                indices[idx++] = start;
                indices[idx++] = start + 1;
            }
        }

        for (int col = 0; col < lineVerts; col++) {
            for (int row = 0; row < divisions; row++) {
                int start = row * lineVerts + col;
                indices[idx++] = start;
                indices[idx++] = start + lineVerts;
            }
        }
        ModelComponent mc = new ModelComponent(vertices, normals, uvs, indices);
        mc.setDrawMode(DrawMode.LINES);
        return mc;
    }

    public ModelComponent torus(float majorRadius, float minorRadius, int majorSegments, int minorSegments) {
        int vCount = (majorSegments + 1) * (minorSegments + 1);
        float[] vertices = new float[vCount * 3];
        float[] normals = new float[vCount * 3];
        float[] uvs = new float[vCount * 2];
        int[] indices = new int[majorSegments * minorSegments * 6];

        for (int maj = 0; maj <= majorSegments; maj++) {
            float u = (float) maj / majorSegments;
            float phi = (float) (2 * Math.PI * maj / majorSegments);
            float cosPhi = (float) Math.cos(phi);
            float sinPhi = (float) Math.sin(phi);

            for (int min = 0; min <= minorSegments; min++) {
                float v = (float) min / minorSegments;
                float theta = (float) (2 * Math.PI * min / minorSegments);
                float cosTheta = (float) Math.cos(theta);
                float sinTheta = (float) Math.sin(theta);

                // Centre of the tube at this major angle
                float cx = majorRadius * cosPhi;
                float cz = majorRadius * sinPhi;

                float nx = cosPhi * cosTheta;
                float ny = sinTheta;
                float nz = sinPhi * cosTheta;

                int i = maj * (minorSegments + 1) + min;

                vertices[i * 3] = cx + minorRadius * nx;
                vertices[i * 3 + 1] = minorRadius * ny;
                vertices[i * 3 + 2] = cz + minorRadius * nz;

                normals[i * 3] = nx;
                normals[i * 3 + 1] = ny;
                normals[i * 3 + 2] = nz;

                uvs[i * 2] = u;
                uvs[i * 2 + 1] = v;
            }
        }

        int idx = 0;
        for (int maj = 0; maj < majorSegments; maj++) {
            for (int min = 0; min < minorSegments; min++) {
                int tl = maj * (minorSegments + 1) + min;
                int tr = tl + 1;
                int bl = tl + (minorSegments + 1);
                int br = bl + 1;

                indices[idx++] = tl;
                indices[idx++] = bl;
                indices[idx++] = tr;
                indices[idx++] = tr;
                indices[idx++] = bl;
                indices[idx++] = br;
            }
        }

        return new ModelComponent(vertices, normals, uvs, indices);
    }

    // Capsule: cylinder body with hemispherical caps.
    // radius: radius of the body and caps.
    // height: total height including both caps (minimum 2*radius).
    // slices: radial segments. stacks: latitudinal segments per hemisphere.
    public ModelComponent capsule(float radius, float height, int slices, int stacks) {
        float bodyHeight = Math.max(0, height - 2 * radius);
        float halfBody = bodyHeight * 0.5f;

        // Vertices: top cap + body rings + bottom cap
        // Top hemisphere: (stacks+1) rings of (slices+1) verts
        // Bottom hemisphere: (stacks+1) rings of (slices+1) verts
        // They share no rings so UVs are clean.
        int ringsPerCap = stacks + 1;
        int bodyRings = 2; // top and bottom edge of the cylindrical body
        int totalRings = ringsPerCap * 2 + bodyRings;
        int vCount = totalRings * (slices + 1);

        float[] vertices = new float[vCount * 3];
        float[] normals = new float[vCount * 3];
        float[] uvs = new float[vCount * 2];

        int ring = 0;

        // Top hemisphere (apex at +halfBody+radius, opening downward)
        for (int stack = 0; stack <= stacks; stack++) {
            float phi = (float) (Math.PI * 0.5 * stack / stacks); // 0 at apex, PI/2 at equator
            float sinPhi = (float) Math.sin(phi);
            float cosPhi = (float) Math.cos(phi);
            float ringY = halfBody + radius * cosPhi;
            float v = (float) stack / (stacks * 2 + 1); // normalized over full height

            for (int slice = 0; slice <= slices; slice++) {
                float theta = (float) (2 * Math.PI * slice / slices);
                float cosT = (float) Math.cos(theta);
                float sinT = (float) Math.sin(theta);

                int i = ring * (slices + 1) + slice;
                float nx = cosT * sinPhi;
                float ny = cosPhi;
                float nz = sinT * sinPhi;

                vertices[i * 3] = nx * radius;
                vertices[i * 3 + 1] = ringY;
                vertices[i * 3 + 2] = nz * radius;

                normals[i * 3] = nx;
                normals[i * 3 + 1] = ny;
                normals[i * 3 + 2] = nz;

                uvs[i * 2] = (float) slice / slices;
                uvs[i * 2 + 1] = 1 - v;
            }
            ring++;
        }

        // Body — top edge ring (y = +halfBody)
        {
            float v = (float) stacks / (stacks * 2 + 1);
            for (int slice = 0; slice <= slices; slice++) {
                float theta = (float) (2 * Math.PI * slice / slices);
                float cosT = (float) Math.cos(theta);
                float sinT = (float) Math.sin(theta);

                int i = ring * (slices + 1) + slice;
                vertices[i * 3] = cosT * radius;
                vertices[i * 3 + 1] = halfBody;
                vertices[i * 3 + 2] = sinT * radius;

                normals[i * 3] = cosT;
                normals[i * 3 + 1] = 0;
                normals[i * 3 + 2] = sinT;

                uvs[i * 2] = (float) slice / slices;
                uvs[i * 2 + 1] = 1 - v;
            }
            ring++;
        }

        // Body — bottom edge ring (y = -halfBody)
        {
            float v = (float) (stacks + 1) / (stacks * 2 + 1);
            for (int slice = 0; slice <= slices; slice++) {
                float theta = (float) (2 * Math.PI * slice / slices);
                float cosT = (float) Math.cos(theta);
                float sinT = (float) Math.sin(theta);

                int i = ring * (slices + 1) + slice;
                vertices[i * 3] = cosT * radius;
                vertices[i * 3 + 1] = -halfBody;
                vertices[i * 3 + 2] = sinT * radius;

                normals[i * 3] = cosT;
                normals[i * 3 + 1] = 0;
                normals[i * 3 + 2] = sinT;

                uvs[i * 2] = (float) slice / slices;
                uvs[i * 2 + 1] = 1 - v;
            }
            ring++;
        }

        // Bottom hemisphere (opening upward, nadir at -halfBody-radius)
        for (int stack = 0; stack <= stacks; stack++) {
            float phi = (float) (Math.PI * 0.5 * (stacks - stack) / stacks); // PI/2 at equator, 0 at nadir
            float sinPhi = (float) Math.sin(phi);
            float cosPhi = (float) Math.cos(phi);
            float ringY = -halfBody - radius * cosPhi;
            float v = (float) (stacks + 2 + stack) / (stacks * 2 + 1);

            for (int slice = 0; slice <= slices; slice++) {
                float theta = (float) (2 * Math.PI * slice / slices);
                float cosT = (float) Math.cos(theta);
                float sinT = (float) Math.sin(theta);

                int i = ring * (slices + 1) + slice;
                float nx = cosT * sinPhi;
                float ny = -cosPhi;
                float nz = sinT * sinPhi;

                vertices[i * 3] = nx * radius;
                vertices[i * 3 + 1] = ringY;
                vertices[i * 3 + 2] = nz * radius;

                normals[i * 3] = nx;
                normals[i * 3 + 1] = ny;
                normals[i * 3 + 2] = nz;

                uvs[i * 2] = (float) slice / slices;
                uvs[i * 2 + 1] = 1 - v;
            }
            ring++;
        }

        // Indices — quad strips between consecutive rings
        int totalRingsForQuads = totalRings - 1;
        int[] indices = new int[totalRingsForQuads * slices * 6];
        int idx = 0;

        for (int r = 0; r < totalRings - 1; r++) {
            for (int slice = 0; slice < slices; slice++) {
                int tl = r * (slices + 1) + slice;
                int tr = tl + 1;
                int bl = tl + (slices + 1);
                int br = bl + 1;

                indices[idx++] = tl;
                indices[idx++] = bl;
                indices[idx++] = tr;
                indices[idx++] = tr;
                indices[idx++] = bl;
                indices[idx++] = br;
            }
        }

        return new ModelComponent(vertices, normals, uvs, indices);
    }
}