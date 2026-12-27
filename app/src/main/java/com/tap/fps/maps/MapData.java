package com.tap.fps.maps;

import java.util.ArrayList;
import java.util.List;

public class MapData {
    public enum MaterialType {
        CONCRETE, METAL, WOOD, STONE, SAND, GRASS, SNOW, ASPHALT, BRICK, RUST, FOLIAGE, WATER, CRATE, GLASS
    }

    public enum ShapeType {
        BOX, RAMP_POS_X, RAMP_NEG_X, RAMP_POS_Z, RAMP_NEG_Z, CYLINDER, CONE, DOME
    }

    public static class MapBlock {
        public final float cx, cy, cz; // center
        public final float sx, sy, sz; // full size
        public final MaterialType material;
        public final ShapeType shape;
        public final boolean collidable;
        public final boolean vaultable;
        public final float tintR, tintG, tintB;
        public final float tileScale;

        public MapBlock(float cx, float cy, float cz, float sx, float sy, float sz,
                        MaterialType material, ShapeType shape, boolean collidable, boolean vaultable,
                        float tintR, float tintG, float tintB, float tileScale) {
            this.cx = cx; this.cy = cy; this.cz = cz;
            this.sx = sx; this.sy = sy; this.sz = sz;
            this.material = material;
            this.shape = shape;
            this.collidable = collidable;
            this.vaultable = vaultable;
            this.tintR = tintR; this.tintG = tintG; this.tintB = tintB;
            this.tileScale = tileScale;
        }

        public float minX() { return cx - sx * 0.5f; }
        public float maxX() { return cx + sx * 0.5f; }
        public float minY() { return cy - sy * 0.5f; }
        public float maxY() { return cy + sy * 0.5f; }
        public float minZ() { return cz - sz * 0.5f; }
        public float maxZ() { return cz + sz * 0.5f; }

        public float sampleRampTopY(float wx, float wz) {
            float u = (wx - minX()) / Math.max(0.001f, sx);
            float v = (wz - minZ()) / Math.max(0.001f, sz);
            u = Math.max(0f, Math.min(1f, u));
            v = Math.max(0f, Math.min(1f, v));
            switch (shape) {
                case RAMP_POS_X: return minY() + u * sy;
                case RAMP_NEG_X: return minY() + (1f - u) * sy;
                case RAMP_POS_Z: return minY() + v * sy;
                case RAMP_NEG_Z: return minY() + (1f - v) * sy;
                default: return maxY();
            }
        }
    }

    public static class NavNode {
        public final int id;
        public final float x, y, z;
        public final List<Integer> neighbors = new ArrayList<>();

        public NavNode(int id, float x, float y, float z) {
            this.id = id; this.x = x; this.y = y; this.z = z;
        }
    }

    public static class LightPost {
        public final float x, y, z;
        public final float r, g, b;

        public LightPost(float x, float y, float z, float r, float g, float b) {
            this.x = x; this.y = y; this.z = z;
            this.r = r; this.g = g; this.b = b;
        }
    }

    public final MapId mapId;
    public LightingVariant lighting;
    public final float halfExtentX;
    public final float halfExtentZ;
    public final MaterialType groundMaterial;
    public final float groundTintR, groundTintG, groundTintB;

    public final List<MapBlock> blocks = new ArrayList<>();
    public final List<float[]> alphaSpawns = new ArrayList<>();
    public final List<float[]> bravoSpawns = new ArrayList<>();
    public final List<float[]> objectiveCoords = new ArrayList<>();
    public final List<float[]> escortWaypoints = new ArrayList<>();
    public final List<NavNode> navNodes = new ArrayList<>();
    public final List<LightPost> lightPosts = new ArrayList<>();

    public MapData(MapId mapId, LightingVariant lighting, float halfExtentX, float halfExtentZ,
                   MaterialType groundMaterial, float groundTintR, float groundTintG, float groundTintB) {
        this.mapId = mapId;
        this.lighting = lighting;
        this.halfExtentX = halfExtentX;
        this.halfExtentZ = halfExtentZ;
        this.groundMaterial = groundMaterial;
        this.groundTintR = groundTintR;
        this.groundTintG = groundTintG;
        this.groundTintB = groundTintB;
    }

    public void addBox(float cx, float minY, float cz, float sx, float sy, float sz,
                       MaterialType mat, boolean collidable, boolean vaultable) {
        blocks.add(new MapBlock(cx, minY + sy * 0.5f, cz, sx, sy, sz, mat, ShapeType.BOX,
                collidable, vaultable, 1f, 1f, 1f, 0.35f));
    }

    public void addTintedBox(float cx, float minY, float cz, float sx, float sy, float sz,
                             MaterialType mat, boolean collidable, boolean vaultable,
                             float r, float g, float b, float tileScale) {
        blocks.add(new MapBlock(cx, minY + sy * 0.5f, cz, sx, sy, sz, mat, ShapeType.BOX,
                collidable, vaultable, r, g, b, tileScale));
    }

    public void addRamp(float cx, float minY, float cz, float sx, float sy, float sz,
                        ShapeType dir, MaterialType mat) {
        blocks.add(new MapBlock(cx, minY + sy * 0.5f, cz, sx, sy, sz, mat, dir,
                true, false, 0.92f, 0.92f, 0.92f, 0.4f));
    }

    public void addCylinder(float cx, float minY, float cz, float diameter, float height,
                            MaterialType mat, boolean collidable, float r, float g, float b) {
        blocks.add(new MapBlock(cx, minY + height * 0.5f, cz, diameter, height, diameter, mat,
                ShapeType.CYLINDER, collidable, false, r, g, b, 0.45f));
    }

    public void addDome(float cx, float minY, float cz, float diameter, float height,
                        MaterialType mat, boolean collidable, float r, float g, float b) {
        blocks.add(new MapBlock(cx, minY + height * 0.5f, cz, diameter, height, diameter, mat,
                ShapeType.DOME, collidable, false, r, g, b, 0.45f));
    }

    public void addTree(float x, float z, float scale, boolean pine) {
        addCylinder(x, 0f, z, 0.55f * scale, 3.6f * scale, MaterialType.WOOD, true, 0.8f, 0.72f, 0.65f);
        if (pine) {
            blocks.add(new MapBlock(x, 4.2f * scale, z, 2.8f * scale, 2.4f * scale, 2.8f * scale,
                    MaterialType.FOLIAGE, ShapeType.CONE, false, false, 0.62f, 0.85f, 0.70f, 0.6f));
            blocks.add(new MapBlock(x, 5.8f * scale, z, 1.9f * scale, 2.0f * scale, 1.9f * scale,
                    MaterialType.FOLIAGE, ShapeType.CONE, false, false, 0.75f, 0.95f, 0.82f, 0.6f));
        } else {
            addDome(x, 3.0f * scale, z, 3.4f * scale, 2.4f * scale, MaterialType.FOLIAGE, false, 0.72f, 0.95f, 0.65f);
        }
    }

    public void addLightPost(float x, float z, float r, float g, float b) {
        addCylinder(x, 0f, z, 0.25f, 5.2f, MaterialType.METAL, false, 0.5f, 0.54f, 0.58f);
        blocks.add(new MapBlock(x, 5.25f, z, 0.65f, 0.26f, 0.65f, MaterialType.GLASS,
                ShapeType.BOX, false, false, r, g, b, 1f));
        lightPosts.add(new LightPost(x, 5.2f, z, r, g, b));
    }

    public float sampleGroundHeight(float wx, float wz, float currentY) {
        float best = 0f;
        for (int i = 0; i < blocks.size(); i++) {
            MapBlock b = blocks.get(i);
            if (!b.collidable) continue;
            if (wx >= b.minX() - 0.22f && wx <= b.maxX() + 0.22f && wz >= b.minZ() - 0.22f && wz <= b.maxZ() + 0.22f) {
                float top = b.shape == ShapeType.BOX || b.shape == ShapeType.CYLINDER || b.shape == ShapeType.DOME
                        ? b.maxY() : b.sampleRampTopY(wx, wz);
                if (top <= currentY + 0.85f && top > best) {
                    best = top;
                }
            }
        }
        return best;
    }

    public boolean hasLineOfSight(float x0, float y0, float z0, float x1, float y1, float z1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 0.01f) return true;
        float invDx = Math.abs(dx) > 1e-5f ? 1f / dx : 1e9f;
        float invDy = Math.abs(dy) > 1e-5f ? 1f / dy : 1e9f;
        float invDz = Math.abs(dz) > 1e-5f ? 1f / dz : 1e9f;

        for (int i = 0; i < blocks.size(); i++) {
            MapBlock b = blocks.get(i);
            if (!b.collidable || b.shape == ShapeType.RAMP_POS_X || b.shape == ShapeType.RAMP_NEG_X
                    || b.shape == ShapeType.RAMP_POS_Z || b.shape == ShapeType.RAMP_NEG_Z) continue;
            float hitT = rayIntersectAabb(x0, y0, z0, invDx, invDy, invDz,
                    b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
            if (hitT >= 0f && hitT < 0.99f) {
                return false;
            }
        }
        return true;
    }

    public float raycast(float ox, float oy, float oz, float dx, float dy, float dz, float maxDist) {
        float invDx = Math.abs(dx) > 1e-5f ? 1f / dx : 1e9f;
        float invDy = Math.abs(dy) > 1e-5f ? 1f / dy : 1e9f;
        float invDz = Math.abs(dz) > 1e-5f ? 1f / dz : 1e9f;
        float best = maxDist;
        // Ground plane y=0
        if (dy < -1e-4f) {
            float tg = -oy / dy;
            if (tg >= 0f && tg < best) best = tg;
        }
        for (int i = 0; i < blocks.size(); i++) {
            MapBlock b = blocks.get(i);
            if (!b.collidable) continue;
            float t = rayIntersectAabb(ox, oy, oz, invDx, invDy, invDz,
                    b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
            if (t >= 0f && t < best) {
                best = t;
            }
        }
        return best;
    }

    public static float rayIntersectAabb(float ox, float oy, float oz, float invDx, float invDy, float invDz,
                                         float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        float tx1 = (minX - ox) * invDx;
        float tx2 = (maxX - ox) * invDx;
        float tmin = Math.min(tx1, tx2);
        float tmax = Math.max(tx1, tx2);

        float ty1 = (minY - oy) * invDy;
        float ty2 = (maxY - oy) * invDy;
        tmin = Math.max(tmin, Math.min(ty1, ty2));
        tmax = Math.min(tmax, Math.max(ty1, ty2));

        float tz1 = (minZ - oz) * invDz;
        float tz2 = (maxZ - oz) * invDz;
        tmin = Math.max(tmin, Math.min(tz1, tz2));
        tmax = Math.min(tmax, Math.max(tz1, tz2));

        if (tmax >= Math.max(0f, tmin)) {
            return tmin >= 0f ? tmin : tmax;
        }
        return -1f;
    }
}
