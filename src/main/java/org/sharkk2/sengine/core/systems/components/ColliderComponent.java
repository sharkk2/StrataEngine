package org.sharkk2.sengine.core.systems.components;

import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.sharkk2.sengine.core.classes.Bounds;
import org.sharkk2.sengine.core.classes.Component;

public class ColliderComponent extends Component {
    private final ModelComponent mesh;

    private final Vector3f tA = new Vector3f(), tB = new Vector3f(), tC = new Vector3f();
    private final Vector3f cx = new Vector3f(), cy = new Vector3f(), cz = new Vector3f();
    private final Vector3f tAxis = new Vector3f();
    private final Vector3f[] tEdges = {new Vector3f(), new Vector3f(), new Vector3f()};
    private final Matrix4f inv = new Matrix4f();
    private final Vector3f lmin = new Vector3f(), lmax = new Vector3f();

    public ColliderComponent(ModelComponent mesh) {
        this.mesh = mesh;
    }



    public Bounds getBounds() {return mesh.bounds;}
    public ModelComponent getMesh() {return mesh;}

    public boolean quickOverlap(Bounds other) {
        return mesh.bounds.worldMin.x <= other.worldMax.x && mesh.bounds.worldMax.x >= other.worldMin.x
                && mesh.bounds.worldMin.y <= other.worldMax.y && mesh.bounds.worldMax.y >= other.worldMin.y
                && mesh.bounds.worldMin.z <= other.worldMax.z && mesh.bounds.worldMax.z >= other.worldMin.z;
    }

    public Vector3f testCollision(ColliderComponent other, boolean triangleTesting) {
        Vector3f mtv = testCollision(other.mesh.bounds);
        if (!triangleTesting || mtv == null) return mtv;
        return trianglesHit(other.mesh);
    }

    public Vector3f testCollision(Bounds other) {
        // https://dyn4j.org/2010/01/sat/
        // "If, for all axes, the shape's projections overlap, then we can conclude that the shapes are intersecting."

        if (!quickOverlap(other)) return null; // cheap AABB reject
        Vector3f ax0 = new Vector3f(); mesh.bounds.obbAxes.getColumn(0, ax0);
        Vector3f ax1 = new Vector3f(); mesh.bounds.obbAxes.getColumn(1, ax1);
        Vector3f ax2 = new Vector3f(); mesh.bounds.obbAxes.getColumn(2, ax2);
        Vector3f bx0 = new Vector3f(); other.obbAxes.getColumn(0, bx0);
        Vector3f bx1 = new Vector3f(); other.obbAxes.getColumn(1, bx1);
        Vector3f bx2 = new Vector3f(); other.obbAxes.getColumn(2, bx2);

        Vector3f[] aAxes = {ax0, ax1, ax2};
        Vector3f[] bAxes = {bx0, bx1, bx2};

        Vector3f[] testAxes = new Vector3f[15]; // could use a List??
        int count = 0;
        for (Vector3f a : aAxes) testAxes[count++] = a;
        for (Vector3f b : bAxes) testAxes[count++] = b;
        for (Vector3f a : aAxes) {
            for (Vector3f b : bAxes) {
                Vector3f cross = new Vector3f(a).cross(b);
                if (cross.lengthSquared() < 1e-6f) continue; // edges parallel here, axis is degenerate, skip it
                testAxes[count++] = cross.normalize();
            }
        }

        float minOverlap = Float.MAX_VALUE;
        Vector3f mtvAxis = null;

        for (int i = 0; i < count; i++) {
            Vector3f axis = testAxes[i];
            float overlap = overlapOnAxis(mesh.bounds, other, axis);
            if (overlap <= 0) return null; // found a separating axis, no collision

            if (overlap < minOverlap) {
                minOverlap = overlap;
                mtvAxis = axis;
            }
        }

        if (mtvAxis == null) return null;

        Vector3f centerDelta = new Vector3f(mesh.bounds.worldCenter).sub(other.worldCenter); // this - other, not other - this
        if (centerDelta.dot(mtvAxis) < 0) mtvAxis.negate();

        return mtvAxis.mul(minOverlap);
    }

    private Vector3f trianglesHit(ModelComponent m) {
        Bounds b = mesh.bounds;
        b.obbAxes.getColumn(0, cx);
        b.obbAxes.getColumn(1, cy);
        b.obbAxes.getColumn(2, cz);
        Matrix4f w = m.getOwner().transform.calculateWorldMatrix();
        w.invert(inv);
        inv.transformAab(b.worldMin.x, b.worldMin.y, b.worldMin.z,
                b.worldMax.x, b.worldMax.y, b.worldMax.z, lmin, lmax);
        float[] tb = m.getTriangleBounds();

        Vector3f h = b.obbHalfExtents;
        float bestDepth = 0;
        Vector3f push = null;

        for (int i = 0, t = 0; i < m.indices.length; i += 3, t += 6) {
            if (tb[t] > lmax.x || tb[t + 3] < lmin.x || tb[t + 1] > lmax.y || tb[t + 4] < lmin.y || tb[t + 2] > lmax.z || tb[t + 5] < lmin.z) continue; // cheap reject

            toBoxSpace(m, w, m.indices[i] * 3, tA);
            toBoxSpace(m, w, m.indices[i + 1] * 3, tB);
            toBoxSpace(m, w, m.indices[i + 2] * 3, tC);
            if (!triOverlapsBox(tA, tB, tC, b.obbHalfExtents)) continue;
            tAxis.set(tB).sub(tA).cross(tEdges[0].set(tC).sub(tA));
            if (tAxis.lengthSquared() < 1e-12f) continue;

            tAxis.normalize();
            float d = tAxis.dot(tA);
            float depth = h.x * Math.abs(tAxis.x) + h.y * Math.abs(tAxis.y) + h.z * Math.abs(tAxis.z) - Math.abs(d);
            if (depth > bestDepth) {
                bestDepth = depth;
                push = new Vector3f(tAxis).mul(d > 0 ? -depth : depth);
            }
        }

        if (push == null) return null;
        return new Vector3f().fma(push.x, cx).fma(push.y, cy).fma(push.z, cz);
    }


    // triangle vs origin-centered AABB (half extents h), SAT
    private boolean triOverlapsBox(Vector3f a, Vector3f b, Vector3f c, Vector3f h) {
        // 3 box face axes
        if (Math.min(a.x, Math.min(b.x, c.x)) > h.x || Math.max(a.x, Math.max(b.x, c.x)) < -h.x) return false;
        if (Math.min(a.y, Math.min(b.y, c.y)) > h.y || Math.max(a.y, Math.max(b.y, c.y)) < -h.y) return false;
        if (Math.min(a.z, Math.min(b.z, c.z)) > h.z || Math.max(a.z, Math.max(b.z, c.z)) < -h.z) return false;

        tEdges[0].set(b).sub(a);
        tEdges[1].set(c).sub(b);
        tEdges[2].set(a).sub(c);

        // triangle normal
        tAxis.set(tEdges[0]).cross(tEdges[1]);
        float r = h.x * Math.abs(tAxis.x) + h.y * Math.abs(tAxis.y) + h.z * Math.abs(tAxis.z);
        if (Math.abs(tAxis.dot(a)) > r) return false;

        // 9 edge cross axes (box axis x triangle edge)
        for (Vector3f e : tEdges) {
            for (int k = 0; k < 3; k++) {
                if (k == 0) tAxis.set(0, -e.z, e.y);
                else if (k == 1) tAxis.set(e.z, 0, -e.x);
                else tAxis.set(-e.y, e.x, 0);
                float p0 = tAxis.dot(a), p1 = tAxis.dot(b), p2 = tAxis.dot(c);
                r = h.x * Math.abs(tAxis.x) + h.y * Math.abs(tAxis.y) + h.z * Math.abs(tAxis.z);
                if (Math.min(p0, Math.min(p1, p2)) > r || Math.max(p0, Math.max(p1, p2)) < -r) return false;
            }
        }
        return true;
    }

    private void toBoxSpace(ModelComponent m, Matrix4f w, int v, Vector3f out) {
        out.set(m.vertices[v], m.vertices[v + 1], m.vertices[v + 2]);
        w.transformPosition(out).sub(mesh.bounds.worldCenter);
        out.set(out.dot(cx), out.dot(cy), out.dot(cz));
    }

    private float overlapOnAxis(Bounds a, Bounds b, Vector3f axis) {
        float radiusA = projectedRadius(a, axis);
        float radiusB = projectedRadius(b, axis);
        float centerA = a.worldCenter.dot(axis);
        float centerB = b.worldCenter.dot(axis);
        return (radiusA + radiusB) - Math.abs(centerA - centerB);
    }

    private float projectedRadius(Bounds box, Vector3f axis) {
        Vector3f col = new Vector3f();
        box.obbAxes.getColumn(0, col);
        float r = Math.abs(col.dot(axis)) * box.obbHalfExtents.x;
        box.obbAxes.getColumn(1, col);
        r += Math.abs(col.dot(axis)) * box.obbHalfExtents.y;
        box.obbAxes.getColumn(2, col);
        r += Math.abs(col.dot(axis)) * box.obbHalfExtents.z;
        return r;
    }

    @Override
    protected void onObjectAttach() {}

    @Override
    protected void onObjectDetach() {}

    @Override
    protected void onUpdate() {}

    @Override
    protected void onDestroy() {}

    @Override
    public Component copy() {
        return new ColliderComponent(mesh);
    }
}