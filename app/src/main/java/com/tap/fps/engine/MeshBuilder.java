package com.tap.fps.engine;

import java.util.ArrayList;
import java.util.List;

public final class MeshBuilder {
    private MeshBuilder() {}

    private static void addVert(List<Float> v, float x, float y, float z,
                                float nx, float ny, float nz, float u, float tv) {
        v.add(x); v.add(y); v.add(z);
        v.add(nx); v.add(ny); v.add(nz);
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
        // Front (+Z)
        addQuad(v, idx, -h,-h, h,  h,-h, h,  h, h, h, -h, h, h,  0,0,1, 1,1);
        // Back (-Z)
        addQuad(v, idx,  h,-h,-h, -h,-h,-h, -h, h,-h,  h, h,-h,  0,0,-1, 1,1);
        // Right (+X)
        addQuad(v, idx,  h,-h, h,  h,-h,-h,  h, h,-h,  h, h, h,  1,0,0, 1,1);
        // Left (-X)
        addQuad(v, idx, -h,-h,-h, -h,-h, h, -h, h, h, -h, h,-h, -1,0,0, 1,1);
        // Top (+Y)
        addQuad(v, idx, -h, h, h,  h, h, h,  h, h,-h, -h, h,-h,  0,1,0, 1,1);
        // Bottom (-Y)
        addQuad(v, idx, -h,-h,-h,  h,-h,-h,  h,-h, h, -h,-h, h,  0,-1,0, 1,1);
        return build(v, idx);
    }

    public static Mesh createGroundQuad(float uvRepeat) {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        addQuad(v, idx, -h, 0f, h,  h, 0f, h,  h, 0f,-h, -h, 0f,-h,  0,1,0, uvRepeat, uvRepeat);
        return build(v, idx);
    }

    public static Mesh createFlatQuad() {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        addQuad(v, idx, -h, 0f, h,  h, 0f, h,  h, 0f,-h, -h, 0f,-h,  0,1,0, 1f, 1f);
        return build(v, idx);
    }

    public static Mesh createRampPosZ() {
        // Slopes up toward +Z (low at -Z, high at +Z)
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float h = 0.5f;
        // Slope face
        float invL = (float) (1.0 / Math.sqrt(2.0));
        addQuad(v, idx, -h,-h,-h,  h,-h,-h,  h, h, h, -h, h, h,  0, invL, -invL, 1,1);
        // Back wall (+Z)
        addQuad(v, idx, -h,-h, h,  h,-h, h,  h, h, h, -h, h, h,  0,0,1, 1,1);
        // Bottom
        addQuad(v, idx, -h,-h,-h, -h,-h, h,  h,-h, h,  h,-h,-h,  0,-1,0, 1,1);
        // Left tri
        short b = (short) (v.size() / 8);
        addVert(v, -h,-h,-h, -1,0,0, 0,1);
        addVert(v, -h,-h, h, -1,0,0, 1,1);
        addVert(v, -h, h, h, -1,0,0, 1,0);
        idx.add(b); idx.add((short) (b+1)); idx.add((short) (b+2));
        // Right tri
        b = (short) (v.size() / 8);
        addVert(v,  h,-h, h,  1,0,0, 0,1);
        addVert(v,  h,-h,-h,  1,0,0, 1,1);
        addVert(v,  h, h, h,  1,0,0, 0,0);
        idx.add(b); idx.add((short) (b+1)); idx.add((short) (b+2));
        return build(v, idx);
    }

    public static Mesh createCylinder(int segments) {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segments; i++) {
            double a0 = (2.0 * Math.PI * i) / segments;
            double a1 = (2.0 * Math.PI * (i + 1)) / segments;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
            float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float nx = (float) Math.cos((a0 + a1) * 0.5);
            float nz = (float) Math.sin((a0 + a1) * 0.5);
            addQuad(v, idx, x0,-h,z0, x1,-h,z1, x1,h,z1, x0,h,z0, nx,0,nz, 1f/segments, 1f);
            // Top cap tri
            short bt = (short) (v.size() / 8);
            addVert(v, 0, h, 0, 0,1,0, 0.5f, 0.5f);
            addVert(v, x0, h, z0, 0,1,0, 0.5f + x0, 0.5f + z0);
            addVert(v, x1, h, z1, 0,1,0, 0.5f + x1, 0.5f + z1);
            idx.add(bt); idx.add((short)(bt+1)); idx.add((short)(bt+2));
        }
        return build(v, idx);
    }

    public static Mesh createCone(int segments) {
        List<Float> v = new ArrayList<>();
        List<Short> idx = new ArrayList<>();
        float r = 0.5f, h = 0.5f;
        for (int i = 0; i < segments; i++) {
            double a0 = (2.0 * Math.PI * i) / segments;
            double a1 = (2.0 * Math.PI * (i + 1)) / segments;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
            float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float nx = (float) Math.cos((a0 + a1) * 0.5) * 0.8f;
            float nz = (float) Math.sin((a0 + a1) * 0.5) * 0.8f;
            short b = (short) (v.size() / 8);
            addVert(v, x0, -h, z0, nx, 0.5f, nz, 0f, 1f);
            addVert(v, x1, -h, z1, nx, 0.5f, nz, 1f, 1f);
            addVert(v, 0f, h, 0f, nx, 0.5f, nz, 0.5f, 0f);
            idx.add(b); idx.add((short)(b+1)); idx.add((short)(b+2));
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
                float x00 = (float) (Math.cos(p0) * Math.cos(t0)) * r;
                float y00 = (float) Math.sin(p0) - 0.5f;
                float z00 = (float) (Math.cos(p0) * Math.sin(t0)) * r;

                float x10 = (float) (Math.cos(p0) * Math.cos(t1)) * r;
                float y10 = y00;
                float z10 = (float) (Math.cos(p0) * Math.sin(t1)) * r;

                float x11 = (float) (Math.cos(p1) * Math.cos(t1)) * r;
                float y11 = (float) Math.sin(p1) - 0.5f;
                float z11 = (float) (Math.cos(p1) * Math.sin(t1)) * r;

                float x01 = (float) (Math.cos(p1) * Math.cos(t0)) * r;
                float y01 = y11;
                float z01 = (float) (Math.cos(p1) * Math.sin(t0)) * r;

                float nx = (x00 + x11);
                float ny = (float) Math.sin((p0 + p1) * 0.5);
                float nz = (z00 + z11);
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nl < 1e-4f) nl = 1f;
                addQuad(v, idx, x00,y00,z00, x10,y10,z10, x11,y11,z11, x01,y01,z01,
                        nx/nl, ny/nl, nz/nl, 1f/segs, 1f/rings);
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
                float x00 = (float) (Math.cos(p0) * Math.cos(t0)) * r;
                float y00 = (float) Math.sin(p0) * r;
                float z00 = (float) (Math.cos(p0) * Math.sin(t0)) * r;
                float x10 = (float) (Math.cos(p0) * Math.cos(t1)) * r;
                float y10 = y00;
                float z10 = (float) (Math.cos(p0) * Math.sin(t1)) * r;
                float x11 = (float) (Math.cos(p1) * Math.cos(t1)) * r;
                float y11 = (float) Math.sin(p1) * r;
                float z11 = (float) (Math.cos(p1) * Math.sin(t1)) * r;
                float x01 = (float) (Math.cos(p1) * Math.cos(t0)) * r;
                float y01 = y11;
                float z01 = (float) (Math.cos(p1) * Math.sin(t0)) * r;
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
