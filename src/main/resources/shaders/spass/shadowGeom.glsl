#version 430 core
layout (triangles) in;
layout (triangle_strip, max_vertices = 18) out;

layout(location = 0) in vec2 vUVIn[];
layout(location = 1) in float vOpacityIn[];

uniform mat4 shadowMatrices[6];

out vec2 vUV;
flat out float iOpacity;

bool outsideXY(vec4 a, vec4 b, vec4 c) {
    return (a.x >  a.w && b.x >  b.w && c.x >  c.w) ||
    (a.x < -a.w && b.x < -b.w && c.x < -c.w) ||
    (a.y >  a.w && b.y >  b.w && c.y >  c.w) ||
    (a.y < -a.w && b.y < -b.w && c.y < -c.w) ||
    (a.z >  a.w && b.z >  b.w && c.z >  c.w) ||
    (a.z < -a.w && b.z < -b.w && c.z < -c.w);
}

void main() {
    for (int face = 0; face < 6; face++) {
        vec4 p0 = shadowMatrices[face] * gl_in[0].gl_Position;
        vec4 p1 = shadowMatrices[face] * gl_in[1].gl_Position;
        vec4 p2 = shadowMatrices[face] * gl_in[2].gl_Position;
        if (outsideXY(p0, p1, p2)) continue;

        gl_Layer = face;
        gl_Position = p0; vUV = vUVIn[0]; iOpacity = vOpacityIn[0]; EmitVertex();
        gl_Position = p1; vUV = vUVIn[1]; iOpacity = vOpacityIn[1]; EmitVertex();
        gl_Position = p2; vUV = vUVIn[2]; iOpacity = vOpacityIn[2]; EmitVertex();
        EndPrimitive();
    }
}