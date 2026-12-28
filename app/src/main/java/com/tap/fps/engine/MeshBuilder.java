package com.tap.fps.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * High-poly procedural mesh generator producing smooth beveled boxes, subdivided terrain,
 * dense cylinders/cones/domes/spheres, and fullscreen post-processing quads.
 */
public final class MeshBuilder {
    private MeshBuilder() {}

    private static void addVert(List<Float> v, float x, float y, float z,
                                float nx, float ny, float nz, float u, float tv) {
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-5f) { nx = 0f; ny = 1f; nz = 0f; nl = 1f; }
        v.add(x); v.add(y); v.add(z);
        v.add(nx / nl); v.add(ny / nl); v.add(nz / nl);
        v.add(u); v.add(tv);
    }

    private static void addQuad(List<Float> v, List<Short> idx,
                                float x0, float y0, float z0,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float nx, float ny, float nz, float uMax, float vMax) {
        short base = (short) (v.size() / 8);
        addVert(v, x0, y0, z0, nx, ny, nz, 0f, vMax);
        addVert(v, x1, y1, z1, nx, ny, nz, uMax, vMax);
        addVert(v, x2, y2, z2, nx, ny, nz, uMax, 0f);
        addVert(v, x3, y3, z3, nx, ny, nz, 0f, 0f);
        idx.add(base); idx.add((short) (base + 1)); idx.add((short) (base + 2));
        idx.add(base); idx.add((short) (base + 2)); idx.add((short) (base + 3));
    }

    private static Mesh build(List<Float> v, List<Short> idx) {
        float[] va = new float[v.size()];
        for (int i = 0; i < va.length; i++) va[i] = v.get(i);
        short[] ia = new short[idx.size()];
        for (int i = 0; i < ia.length; i++) ia[i] = idx.get(i);
        return new Mesh(va, ia);
    }

    public static Mesh createUnitBox() {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        addQuad(v, idx, -h,-h, h,  h,-h, h,  h, h, h, -h, h, h,  0,0,1, 1,1);
        addQuad(v, idx,  h,-h,-h, -h,-h,-h, -h, h,-h,  h, h,-h,  0,0,-1, 1,1);
        addQuad(v, idx,  h,-h, h,  h,-h,-h,  h, h,-h,  h, h, h,  1,0,0, 1,1);
        addQuad(v, idx, -h,-h,-h, -h,-h, h, -h, h, h, -h, h,-h, -1,0,0, 1,1);
        addQuad(v, idx, -h, h, h,  h, h, h,  h, h,-h, -h, h,-h,  0,1,0, 1,1);
        addQuad(v, idx, -h,-h,-h,  h,-h,-h,  h,-h, h, -h,-h, h,  0,-1,0, 1,1);
        return build(v, idx);
    }

    /**
     * High-poly chamfered box with smooth rounded corner normals so GGX specular
     * and clearcoat highlights glint naturally across edges.
     */
    public static Mesh createBeveledBox(float bevel, int segsPerEdge) {
        int s = Math.max(2, segsPerEdge);
        float b = Math.max(0.02f, Math.min(0.22f, bevel));
        float inner = 0.5f - b;
        // Generate a subdivided cube projected onto a rounded-box SDF surface (super-smooth!)
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        int[][] faceDirs = {
                {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}
        };
        int[][] uDirs = {
                {1, 0, 0}, {-1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {1, 0, 0}
        };
        int[][] vDirs = {
                {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}
        };

        for (int f = 0; f < 6; f++) {
            float fnx = faceDirs[f][0], fny = faceDirs[f][1], fnz = faceDirs[f][2];
            float ux = uDirs[f][0], uy = uDirs[f][1], uz = uDirs[f][2];
            float vx = vDirs[f][0], vy = vDirs[f][1], vz = vDirs[f][2];
            short base = (short) (v.size() / 8);

            for (int iy = 0; iy <= s; iy++) {
                float tv = (float) iy / s;
                float fv = (tv * 2f - 1f) * 0.5f;
                for (int ix = 0; ix <= s; ix++) {
                    float tu = (float) ix / s;
                    float fu = (tu * 2f - 1f) * 0.5f;
                    float px = fnx * 0.5f + ux * fu + vx * fv;
                    float py = fny * 0.5f + uy * fu + vy * fv;
                    float pz = fnz * 0.5f + uz * fu + vz * fv;

                    // Clamp to inner box core, then normalize residual to rounded bevel radius b
                    float cx = Math.max(-inner, Math.min(inner, px));
                    float cy = Math.max(-inner, Math.min(inner, py));
                    float cz = Math.max(-inner, Math.min(inner, pz));
                    float dx = px - cx, dy = py - cy, dz = pz - cz;
                    float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    float nx, ny, nz;
                    if (dl > 1e-5f) {
                        nx = dx / dl;
                        ny = dy / dl;
                        nz = dz / dl;
                        px = cx + nx * b;
                        py = cy + ny * b;
                        pz = cz + nz * b;
                    } else {
                        nx = fnx;
                        ny = fny;
                        nz = fnz;
                    }
                    addVert(v, px, py, pz, nx, ny, nz, tu, 1f - tv);
                }
            }
            int row = s + 1;
            for (int iy = 0; iy < s; iy++) {
                for (int ix = 0; ix < s; ix++) {
                    short a = (short) (base + iy * row + ix);
                    short c1 = (short) (a + 1);
                    short c2 = (short) (a + row + 1);
                    short c3 = (short) (a + row);
                    idx.add(a); idx.add(c1); idx.add(c2);
                    idx.add(a); idx.add(c2); idx.add(c3);
                }
            }
        }
        return build(v, idx);
    }

    /** Subdivided ground plane for crisp per-vertex shadow/fog/reflection interpolation. */
    public static Mesh createGroundQuad(float uvRepeat) {
        return createSubdividedGround(14, uvRepeat);
    }

    public static Mesh createSubdividedGround(int divs, float uvRepeat) {
        int d = Math.max(1, divs);
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        for (int iz = 0; iz <= d; iz++) {
            float tz = (float) iz / d;
            float z = tz - 0.5f;
            for (int ix = 0; ix <= d; ix++) {
                float tx = (float) ix / d;
                float x = tx - 0.5f;
                addVert(v, x, 0f, z, 0f, 1f, 0f, tx * uvRepeat, (1f - tz) * uvRepeat);
            }
        }
        int row = d + 1;
        for (int iz = 0; iz < d; iz++) {
            for (int ix = 0; ix < d; ix++) {
                short a = (short) (iz * row + ix);
                short b = (short) (a + 1);
                short c = (short) (a + row + 1);
                short e = (short) (a + row);
                idx.add(a); idx.add(e); idx.add(c);
                idx.add(a); idx.add(c); idx.add(b);
            }
        }
        return build(v, idx);
    }

    public static Mesh createFlatQuad() {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        addQuad(v, idx, -h, 0f, h,  h, 0f, h,  h, 0f,-h, -h, 0f,-h,  0,1,0, 1f, 1f);
        return build(v, idx);
    }

    /** Fullscreen NDC quad for post-process bloom, motion blur, and ACES tone mapping. */
    public static Mesh createScreenQuad() {
        float[] v = {
                -1f, -1f, 0f,  0f, 0f, 1f,  0f, 0f,
                 1f, -1f, 0f,  0f, 0f, 1f,  1f, 0f,
                 1f,  1f, 0f,  0f, 0f, 1f,  1f, 1f,
                -1f,  1f, 0f,  0f, 0f, 1f,  0f, 1f
        };
        short[] idx = {0, 1, 2, 0, 2, 3};
        return new Mesh(v, idx);
    }

    public static Mesh createRampPosZ() {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        float invL = (float) (1.0 / Math.sqrt(2.0));
        addQuad(v, idx, -h,-h,-h,  h,-h,-h,  h, h, h, -h, h, h,  0, invL, -invL, 1,1);
        addQuad(v, idx, -h,-h, h,  h,-h, h,  h, h, h, -h, h, h,  0,0,1, 1,1);
        addQuad(v, idx, -h,-h,-h, -h,-h, h,  h,-h, h,  h,-h,-h,  0,-1,0, 1,1);
        short b = (short) (v.size() / 8);
        addVert(v, -h,-h,-h, -1,0,0, 0,1);
        addVert(v, -h,-h, h, -1,0,0, 1,1);
        addVert(v, -h, h, h, -1,0,0, 1,0);
        idx.add(b); idx.add((short) (b+1)); idx.add((short) (b+2));
        b = (short) (v.size() / 8);
        addVert(v,  h,-h, h,  1,0,0, 0,1);
        addVert(v,  h,-h,-h,  1,0,0, 1,1);
        addVert(v,  h, h, h,  1,0,0, 0,0);
        idx.add(b); idx.add((short) (b+1)); idx.add((short) (b+2));
        return build(v, idx);
    }

    /** High-poly smooth cylinder with smooth side normals + top and bottom caps. */
    public static Mesh createCylinder(int segments) {
        int segs = Math.max(12, segments);
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segs; i++) {
            double a0 = (2.0 * Math.PI * i) / segs;
            double a1 = (2.0 * Math.PI * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float x0 = c0 * r, z0 = s0 * r;
            float x1 = c1 * r, z1 = s1 * r;
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;

            short bs = (short) (v.size() / 8);
            addVert(v, x0, -h, z0, c0, 0f, s0, u0, 1f);
            addVert(v, x1, -h, z1, c1, 0f, s1, u1, 1f);
            addVert(v, x1,  h, z1, c1, 0f, s1, u1, 0f);
            addVert(v, x0,  h, z0, c0, 0f, s0, u0, 0f);
            idx.add(bs); idx.add((short)(bs+1)); idx.add((short)(bs+2));
            idx.add(bs); idx.add((short)(bs+2)); idx.add((short)(bs+3));

            // Top cap
            short bt = (short) (v.size() / 8);
            addVert(v, 0, h, 0, 0, 1, 0, 0.5f, 0.5f);
            addVert(v, x0, h, z0, 0, 1, 0, 0.5f + x0, 0.5f + z0);
            addVert(v, x1, h, z1, 0, 1, 0, 0.5f + x1, 0.5f + z1);
            idx.add(bt); idx.add((short)(bt+1)); idx.add((short)(bt+2));

            // Bottom cap
            short bb = (short) (v.size() / 8);
            addVert(v, 0, -h, 0, 0, -1, 0, 0.5f, 0.5f);
            addVert(v, x1, -h, z1, 0, -1, 0, 0.5f + x1, 0.5f + z1);
            addVert(v, x0, -h, z0, 0, -1, 0, 0.5f + x0, 0.5f + z0);
            idx.add(bb); idx.add((short)(bb+1)); idx.add((short)(bb+2));
        }
        return build(v, idx);
    }

    public static Mesh createCone(int segments) {
        int segs = Math.max(12, segments);
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segs; i++) {
            double a0 = (2.0 * Math.PI * i) / segs;
            double a1 = (2.0 * Math.PI * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float cm = (float) Math.cos((a0 + a1) * 0.5), sm = (float) Math.sin((a0 + a1) * 0.5);
            short b = (short) (v.size() / 8);
            addVert(v, c0 * r, -h, s0 * r, c0 * 0.85f, 0.45f, s0 * 0.85f, i / (float) segs, 1f);
            addVert(v, c1 * r, -h, s1 * r, c1 * 0.85f, 0.45f, s1 * 0.85f, (i + 1) / (float) segs, 1f);
            addVert(v, 0f, h, 0f, cm * 0.85f, 0.45f, sm * 0.85f, (i + 0.5f) / segs, 0f);
            idx.add(b); idx.add((short)(b+1)); idx.add((short)(b+2));

            short bb = (short) (v.size() / 8);
            addVert(v, 0f, -h, 0f, 0f, -1f, 0f, 0.5f, 0.5f);
            addVert(v, c1 * r, -h, s1 * r, 0f, -1f, 0f, 0.5f + c1 * r, 0.5f + s1 * r);
            addVert(v, c0 * r, -h, s0 * r, 0f, -1f, 0f, 0.5f + c0 * r, 0.5f + s0 * r);
            idx.add(bb); idx.add((short)(bb+1)); idx.add((short)(bb+2));
        }
        return build(v, idx);
    }

    public static Mesh createDome(int segs, int rings) {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f;
        for (int iy = 0; iy < rings; iy++) {
            double p0 = (Math.PI * 0.5 * iy) / rings;
            double p1 = (Math.PI * 0.5 * (iy + 1)) / rings;
            for (int ix = 0; ix < segs; ix++) {
                double t0 = (2.0 * Math.PI * ix) / segs;
                double t1 = (2.0 * Math.PI * (ix + 1)) / segs;
                float nx00 = (float) (Math.cos(p0) * Math.cos(t0)), ny00 = (float) Math.sin(p0), nz00 = (float) (Math.cos(p0) * Math.sin(t0));
                float nx10 = (float) (Math.cos(p0) * Math.cos(t1)), ny10 = ny00, nz10 = (float) (Math.cos(p0) * Math.sin(t1));
                float nx11 = (float) (Math.cos(p1) * Math.cos(t1)), ny11 = (float) Math.sin(p1), nz11 = (float) (Math.cos(p1) * Math.sin(t1));
                float nx01 = (float) (Math.cos(p1) * Math.cos(t0)), ny01 = ny11, nz01 = (float) (Math.cos(p1) * Math.sin(t0));
                short b = (short) (v.size() / 8);
                addVert(v, nx00 * r, ny00 - 0.5f, nz00 * r, nx00, ny00, nz00, ix / (float) segs, iy / (float) rings);
                addVert(v, nx10 * r, ny10 - 0.5f, nz10 * r, nx10, ny10, nz10, (ix + 1) / (float) segs, iy / (float) rings);
                addVert(v, nx11 * r, ny11 - 0.5f, nz11 * r, nx11, ny11, nz11, (ix + 1) / (float) segs, (iy + 1) / (float) rings);
                addVert(v, nx01 * r, ny01 - 0.5f, nz01 * r, nx01, ny01, nz01, ix / (float) segs, (iy + 1) / (float) rings);
                idx.add(b); idx.add((short)(b+1)); idx.add((short)(b+2));
                idx.add(b); idx.add((short)(b+2)); idx.add((short)(b+3));
            }
        }
        return build(v, idx);
    }

    public static Mesh createSphere(int segs, int rings) {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f;
        for (int iy = 0; iy < rings; iy++) {
            double p0 = -Math.PI * 0.5 + (Math.PI * iy) / rings;
            double p1 = -Math.PI * 0.5 + (Math.PI * (iy + 1)) / rings;
            for (int ix = 0; ix < segs; ix++) {
                double t0 = (2.0 * Math.PI * ix) / segs;
                double t1 = (2.0 * Math.PI * (ix + 1)) / segs;
                float x00 = (float) (Math.cos(p0) * Math.cos(t0)) * r, y00 = (float) Math.sin(p0) * r, z00 = (float) (Math.cos(p0) * Math.sin(t0)) * r;
                float x10 = (float) (Math.cos(p0) * Math.cos(t1)) * r, y10 = y00, z10 = (float) (Math.cos(p0) * Math.sin(t1)) * r;
                float x11 = (float) (Math.cos(p1) * Math.cos(t1)) * r, y11 = (float) Math.sin(p1) * r, z11 = (float) (Math.cos(p1) * Math.sin(t1)) * r;
                float x01 = (float) (Math.cos(p1) * Math.cos(t0)) * r, y01 = y11, z01 = (float) (Math.cos(p1) * Math.sin(t0)) * r;
                short b = (short) (v.size() / 8);
                addVert(v, x00,y00,z00, x00*2,y00*2,z00*2, ix/(float)segs, iy/(float)rings);
                addVert(v, x10,y10,z10, x10*2,y10*2,z10*2, (ix+1)/(float)segs, iy/(float)rings);
                addVert(v, x11,y11,z11, x11*2,y11*2,z11*2, (ix+1)/(float)segs, (iy+1)/(float)rings);
                addVert(v, x01,y01,z01, x01*2,y01*2,z01*2, ix/(float)segs, (iy+1)/(float)rings);
                idx.add(b); idx.add((short)(b+1)); idx.add((short)(b+2));
                idx.add(b); idx.add((short)(b+2)); idx.add((short)(b+3));
            }
        }
        return build(v, idx);
    }
}
