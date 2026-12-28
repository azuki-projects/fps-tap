package com.tap.fps.engine;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import com.tap.fps.maps.MapData.MaterialType;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Procedural PBR Texture Generator:
 * Generates seamless Albedo + Tangent-Space Normal Map + Packed ORM Map
 * (R = Ambient Occlusion, G = Roughness, B = Metalness) using multi-octave FBM noise
 * and Sobel height-field gradients on a background worker thread.
 */
public class TextureLibrary {
    public enum ModelMaterial {
        GUN_METAL, GUN_GRIP, ARMOR_CAMO, CARBON_FIBER, HAZARD_STEEL
    }

    private static class PendingTriplet {
        final MaterialType mat;
        final ModelMaterial modelMat;
        final Bitmap albedo;
        final Bitmap normal;
        final Bitmap orm;
        final int generation;

        PendingTriplet(MaterialType mat, ModelMaterial modelMat,
                       Bitmap albedo, Bitmap normal, Bitmap orm, int generation) {
            this.mat = mat;
            this.modelMat = modelMat;
            this.albedo = albedo;
            this.normal = normal;
            this.orm = orm;
            this.generation = generation;
        }

        void recycle() {
            if (albedo != null && !albedo.isRecycled()) albedo.recycle();
            if (normal != null && !normal.isRecycled()) normal.recycle();
            if (orm != null && !orm.isRecycled()) orm.recycle();
        }
    }

    private final Map<MaterialType, Integer> materialTextures = new EnumMap<>(MaterialType.class);
    private final Map<MaterialType, Integer> materialNormals = new EnumMap<>(MaterialType.class);
    private final Map<MaterialType, Integer> materialOrms = new EnumMap<>(MaterialType.class);

    private final Map<ModelMaterial, Integer> modelTextures = new EnumMap<>(ModelMaterial.class);
    private final Map<ModelMaterial, Integer> modelNormals = new EnumMap<>(ModelMaterial.class);
    private final Map<ModelMaterial, Integer> modelOrms = new EnumMap<>(ModelMaterial.class);

    private final ConcurrentLinkedQueue<PendingTriplet> pendingUploads = new ConcurrentLinkedQueue<>();
    private final AtomicInteger generationCounter = new AtomicInteger(0);

    private int whiteTex = 0;
    private int flatNormalTex = 0;
    private int neutralOrmTex = 0;
    private int shadowBlobTex = 0;
    private int glowTex = 0;
    private int builtSize = 128;

    public void build(int requestedSize) {
        release();
        final int gen = generationCounter.incrementAndGet();
        this.builtSize = Math.max(64, Math.min(256, requestedSize));

        // Ultra-fast base fallback textures (< 3ms) so frame 0/1 commit immediately
        // and SurfaceSyncGroup never hits the 1000ms timeout.
        whiteTex = uploadBitmap(createSolidBitmap(2, 255, 255, 255, 255), false, false);
        flatNormalTex = uploadBitmap(createSolidBitmap(2, 128, 128, 255, 255), false, false);
        // R=255 (full AO), G=153 (~0.60 roughness), B=0 (dielectric)
        neutralOrmTex = uploadBitmap(createSolidBitmap(2, 255, 153, 0, 255), false, false);
        shadowBlobTex = uploadBitmap(createRadialBitmap(32, 0, 0, 0, 175, 2.2f), false, false);
        glowTex = uploadBitmap(createRadialBitmap(32, 255, 240, 190, 255, 1.8f), false, false);

        for (MaterialType mat : MaterialType.values()) {
            materialTextures.put(mat, whiteTex);
            materialNormals.put(mat, flatNormalTex);
            materialOrms.put(mat, neutralOrmTex);
        }
        for (ModelMaterial mm : ModelMaterial.values()) {
            modelTextures.put(mm, whiteTex);
            modelNormals.put(mm, flatNormalTex);
            modelOrms.put(mm, neutralOrmTex);
        }

        final int size = this.builtSize;
        Thread worker = new Thread(() -> {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                Thread.sleep(600);
            } catch (InterruptedException e) {
                return;
            }
            // High-priority weapon & character model PBR triplets FIRST
            int modelSize = Math.max(128, size);
            for (ModelMaterial mm : ModelMaterial.values()) {
                if (generationCounter.get() != gen) return;
                PendingTriplet pt = generateModelTriplet(mm, modelSize, gen);
                if (generationCounter.get() != gen) {
                    pt.recycle();
                    return;
                }
                pendingUploads.add(pt);
            }
            for (MaterialType mat : MaterialType.values()) {
                if (generationCounter.get() != gen) return;
                PendingTriplet pt = generateMaterialTriplet(mat, size, gen);
                if (generationCounter.get() != gen) {
                    pt.recycle();
                    return;
                }
                pendingUploads.add(pt);
            }
        }, "TexGenWorker");
        worker.setDaemon(true);
        worker.start();
    }

    /** Called inside onDrawFrame on the GL thread to stream PBR triplets without stalling startup. */
    public void uploadPending(int maxPerFrame) {
        int currentGen = generationCounter.get();
        int uploaded = 0;
        while (uploaded < maxPerFrame) {
            PendingTriplet pt = pendingUploads.poll();
            if (pt == null) break;
            if (pt.generation != currentGen) {
                pt.recycle();
                continue;
            }
            int newAlbedo = uploadBitmap(pt.albedo, true, true);
            int newNormal = uploadBitmap(pt.normal, true, false);
            int newOrm = uploadBitmap(pt.orm, true, false);
            pt.recycle();

            if (pt.modelMat != null) {
                swapTex(modelTextures, pt.modelMat, newAlbedo, whiteTex);
                swapTex(modelNormals, pt.modelMat, newNormal, flatNormalTex);
                swapTex(modelOrms, pt.modelMat, newOrm, neutralOrmTex);
            } else if (pt.mat != null) {
                swapTex(materialTextures, pt.mat, newAlbedo, whiteTex);
                swapTex(materialNormals, pt.mat, newNormal, flatNormalTex);
                swapTex(materialOrms, pt.mat, newOrm, neutralOrmTex);
            }
            uploaded++;
        }
    }

    private <K> void swapTex(Map<K, Integer> map, K key, int newId, int fallbackId) {
        Integer old = map.put(key, newId);
        if (old != null && old != 0 && old != fallbackId) {
            GLES20.glDeleteTextures(1, new int[]{old}, 0);
        }
    }

    public int get(MaterialType mat) {
        Integer id = materialTextures.get(mat);
        return id != null && id != 0 ? id : whiteTex;
    }

    public int getNormal(MaterialType mat) {
        Integer id = materialNormals.get(mat);
        return id != null && id != 0 ? id : flatNormalTex;
    }

    public int getOrm(MaterialType mat) {
        Integer id = materialOrms.get(mat);
        return id != null && id != 0 ? id : neutralOrmTex;
    }

    public int getModel(ModelMaterial mm) {
        Integer id = modelTextures.get(mm);
        return id != null && id != 0 ? id : whiteTex;
    }

    public int getModelNormal(ModelMaterial mm) {
        Integer id = modelNormals.get(mm);
        return id != null && id != 0 ? id : flatNormalTex;
    }

    public int getModelOrm(ModelMaterial mm) {
        Integer id = modelOrms.get(mm);
        return id != null && id != 0 ? id : neutralOrmTex;
    }

    public int getWhite() { return whiteTex; }
    public int getFlatNormal() { return flatNormalTex; }
    public int getNeutralOrm() { return neutralOrmTex; }
    public int getShadowBlob() { return shadowBlobTex; }
    public int getGlow() { return glowTex; }

    public void release() {
        generationCounter.incrementAndGet();
        PendingTriplet pt;
        while ((pt = pendingUploads.poll()) != null) {
            pt.recycle();
        }
        int cap = materialTextures.size() + materialNormals.size() + materialOrms.size()
                + modelTextures.size() + modelNormals.size() + modelOrms.size() + 5;
        int[] ids = new int[cap];
        int k = 0;
        k = collectIds(materialTextures, whiteTex, ids, k);
        k = collectIds(materialNormals, flatNormalTex, ids, k);
        k = collectIds(materialOrms, neutralOrmTex, ids, k);
        k = collectIds(modelTextures, whiteTex, ids, k);
        k = collectIds(modelNormals, flatNormalTex, ids, k);
        k = collectIds(modelOrms, neutralOrmTex, ids, k);
        if (whiteTex != 0) ids[k++] = whiteTex;
        if (flatNormalTex != 0) ids[k++] = flatNormalTex;
        if (neutralOrmTex != 0) ids[k++] = neutralOrmTex;
        if (shadowBlobTex != 0) ids[k++] = shadowBlobTex;
        if (glowTex != 0) ids[k++] = glowTex;
        if (k > 0) GLES20.glDeleteTextures(k, ids, 0);

        materialTextures.clear();
        materialNormals.clear();
        materialOrms.clear();
        modelTextures.clear();
        modelNormals.clear();
        modelOrms.clear();
        whiteTex = flatNormalTex = neutralOrmTex = shadowBlobTex = glowTex = 0;
    }

    private <K> int collectIds(Map<K, Integer> map, int fallback, int[] out, int k) {
        for (int id : map.values()) {
            if (id != 0 && id != fallback) out[k++] = id;
        }
        return k;
    }

    private int uploadBitmap(Bitmap bmp, boolean repeat, boolean mipmaps) {
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                mipmaps ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int wrap = repeat ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        if (mipmaps) {
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        }
        return tex[0];
    }

    private Bitmap createSolidBitmap(int s, int r, int g, int b, int a) {
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.argb(a, r, g, b));
        return bmp;
    }

    private Bitmap createRadialBitmap(int s, int r, int g, int b, int maxA, float power) {
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[s * s];
        float half = (s - 1) * 0.5f;
        for (int y = 0; y < s; y++) {
            float dy = (y - half) / half;
            for (int x = 0; x < s; x++) {
                float dx = (x - half) / half;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float f = Math.max(0f, 1f - d);
                int a = (int) (Math.pow(f, power) * maxA);
                pixels[y * s + x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        bmp.setPixels(pixels, 0, s, 0, 0, s, s);
        return bmp;
    }

    private static int fastNoise(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >> 13)) * 1274126177;
        return ((h ^ (h >> 16)) & 31) - 16;
    }

    /** Tileable smooth value noise in [0, 1] using modulo period wrap. */
    private static float tileNoise(float x, float y, int period, int seed) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        float fx = x - ix;
        float fy = y - iy;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        int x0 = ((ix % period) + period) % period;
        int y0 = ((iy % period) + period) % period;
        int x1 = (x0 + 1) % period;
        int y1 = (y0 + 1) % period;
        float a = (fastNoise(x0, y0, seed) + 16) / 31f;
        float b = (fastNoise(x1, y0, seed) + 16) / 31f;
        float c = (fastNoise(x0, y1, seed) + 16) / 31f;
        float d = (fastNoise(x1, y1, seed) + 16) / 31f;
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    /** Multi-octave tileable FBM procedural noise in [0, 1]. */
    private static float fbm(float u, float v, int basePeriod, int octaves, int seed) {
        float sum = 0f;
        float amp = 0.5f;
        float norm = 0f;
        int period = basePeriod;
        for (int o = 0; o < octaves; o++) {
            sum += tileNoise(u * period, v * period, period, seed + o * 37) * amp;
            norm += amp;
            amp *= 0.5f;
            period <<= 1;
        }
        return norm > 0f ? sum / norm : 0.5f;
    }

    /** Builds a seamless tangent-space normal map from a normalized height field [0, 1]. */
    private Bitmap generateNormalFromHeight(float[] height, int s, float strength) {
        int[] pixels = new int[s * s];
        int mask = s - 1;
        boolean pow2 = (s & mask) == 0;
        for (int y = 0; y < s; y++) {
            int ym = pow2 ? ((y - 1) & mask) : ((y - 1 + s) % s);
            int yp = pow2 ? ((y + 1) & mask) : ((y + 1) % s);
            int rowOff = y * s;
            for (int x = 0; x < s; x++) {
                int xm = pow2 ? ((x - 1) & mask) : ((x - 1 + s) % s);
                int xp = pow2 ? ((x + 1) & mask) : ((x + 1) % s);

                float tl = height[ym * s + xm];
                float t  = height[ym * s + x];
                float tr = height[ym * s + xp];
                float l  = height[y * s + xm];
                float r  = height[y * s + xp];
                float bl = height[yp * s + xm];
                float b  = height[yp * s + x];
                float br = height[yp * s + xp];

                // Sobel gradient
                float dX = (tr + 2f * r + br) - (tl + 2f * l + bl);
                float dY = (bl + 2f * b + br) - (tl + 2f * t + tr);

                float nx = -dX * strength;
                float ny = -dY * strength;
                float nz = 1f;
                float invLen = 1f / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                int ri = clamp255(Math.round((nx * invLen * 0.5f + 0.5f) * 255f));
                int gi = clamp255(Math.round((ny * invLen * 0.5f + 0.5f) * 255f));
                int bi = clamp255(Math.round((nz * invLen * 0.5f + 0.5f) * 255f));
                pixels[rowOff + x] = 0xFF000000 | (ri << 16) | (gi << 8) | bi;
            }
        }
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        bmp.setPixels(pixels, 0, s, 0, 0, s, s);
        return bmp;
    }

    private PendingTriplet generateMaterialTriplet(MaterialType mat, int s, int gen) {
        int[] albedoPx = new int[s * s];
        int[] ormPx = new int[s * s];
        float[] height = new float[s * s];

        int half = s >> 1;
        int quarter = Math.max(4, s >> 2);
        int sixth = Math.max(4, s / 6);
        int seed = mat.ordinal() * 97 + 13;
        float invS = 1f / s;
        float normalStrength = 2.6f;

        for (int y = 0; y < s; y++) {
            int rowOff = y * s;
            int yModHalf = y % half;
            int yModQuarter = y % quarter;
            int yModSixth = y % sixth;
            int yDivQuarter = y / quarter;
            int yDivSixth = y / sixth;
            float v = y * invS;

            for (int x = 0; x < s; x++) {
                float u = x * invS;
                int n = fastNoise(x, y, seed);
                float fbmVal = fbm(u, v, 4, 3, seed);
                float grain = (fbmVal - 0.5f);

                int r = 140, g = 140, b = 140;
                float h = 0.5f + grain * 0.35f;
                float ao = 0.92f;
                float rough = 0.72f;
                float metal = 0.0f;

                switch (mat) {
                    case CONCRETE: {
                        boolean seam = (x % half < 2) || (yModHalf < 2);
                        int base = seam ? 112 : 158 + Math.round(grain * 38f) + (n >> 2);
                        r = base; g = base + 1; b = base + 4;
                        h = seam ? 0.10f : 0.62f + grain * 0.42f;
                        ao = seam ? 0.42f : 0.88f + grain * 0.16f;
                        rough = seam ? 0.94f : 0.78f + grain * 0.18f;
                        normalStrength = 2.8f;
                        break;
                    }
                    case METAL: {
                        boolean panel = (x % half < 2) || (yModHalf < 2);
                        boolean rivet = (x % quarter >= 2 && x % quarter <= 4) && (yModQuarter >= 2 && yModQuarter <= 4);
                        float brush = tileNoise(u * 4f, v * 32f, 32, seed + 11) - 0.5f;
                        int base = panel ? 84 : (rivet ? 204 : 148 + Math.round(brush * 28f) + (n >> 2));
                        r = base - 4; g = base; b = base + 8;
                        h = panel ? 0.08f : (rivet ? 0.96f : 0.58f + brush * 0.18f);
                        ao = panel ? 0.38f : (rivet ? 0.98f : 0.94f + grain * 0.08f);
                        rough = panel ? 0.84f : (rivet ? 0.22f : 0.32f + brush * 0.18f + (grain > 0.18f ? 0.18f : 0f));
                        metal = panel ? 0.35f : 0.88f;
                        normalStrength = 3.2f;
                        break;
                    }
                    case WOOD: {
                        boolean seam = (yModQuarter < 2);
                        float wave = fbm(u * 1.2f, v * 6f, 4, 2, seed + 23);
                        int stripe = Math.round(((float) Math.sin((v * 26f + wave * 4.5f) * 6.283f)) * 12f);
                        int base = seam ? 62 : 138 + stripe + (n >> 2);
                        r = base + 22; g = base - 2; b = base - 32;
                        h = seam ? 0.08f : 0.55f + (stripe / 40f) + grain * 0.2f;
                        ao = seam ? 0.40f : 0.86f + wave * 0.14f;
                        rough = seam ? 0.95f : 0.58f + wave * 0.24f;
                        normalStrength = 2.6f;
                        break;
                    }
                    case STONE: {
                        int off = (yDivQuarter & 1) * quarter;
                        boolean mortar = (yModQuarter < 2) || ((x + off) % half < 2);
                        int tone = (((yDivQuarter * 7) + ((x + off) / half) * 13) & 3) * 8;
                        int base = mortar ? 98 : 150 + tone + Math.round(grain * 42f);
                        r = base + 4; g = base; b = base - 6;
                        h = mortar ? 0.08f : 0.68f + grain * 0.48f;
                        ao = mortar ? 0.36f : 0.86f + grain * 0.18f;
                        rough = mortar ? 0.96f : 0.72f + grain * 0.24f;
                        normalStrength = 3.8f;
                        break;
                    }
                    case BRICK: {
                        int off = (yDivSixth & 1) * quarter;
                        boolean mortar = (yModSixth < 2) || ((x + off) % half < 2);
                        if (mortar) {
                            r = 166; g = 158; b = 148;
                            h = 0.08f;
                            ao = 0.36f;
                            rough = 0.96f;
                        } else {
                            int vary = (((yDivSixth * 11) + ((x + off) / half) * 5) & 3) * 9;
                            r = 156 + vary + Math.round(grain * 36f);
                            g = 86 + (vary >> 1) + Math.round(grain * 24f);
                            b = 68 + Math.round(grain * 18f);
                            h = 0.72f + grain * 0.32f;
                            ao = 0.88f + grain * 0.14f;
                            rough = 0.82f + grain * 0.14f;
                        }
                        normalStrength = 4.2f;
                        break;
                    }
                    case SAND: {
                        float rip = (float) Math.sin((u * 8f + v * 2.5f + grain * 1.4f) * 6.283f);
                        int ripple = Math.round(rip * 10f);
                        r = 204 + ripple + Math.round(grain * 24f);
                        g = 186 + ripple + Math.round(grain * 22f);
                        b = 148 + ripple + Math.round(grain * 18f);
                        h = 0.50f + rip * 0.32f + grain * 0.22f;
                        ao = 0.84f + rip * 0.10f;
                        rough = 0.86f + grain * 0.14f;
                        normalStrength = 2.4f;
                        break;
                    }
                    case GRASS: {
                        float tuft = fbm(u, v, 8, 3, seed + 5);
                        r = 76 + Math.round(tuft * 24f) + (n >> 2);
                        g = 122 + Math.round(tuft * 44f) + (n >> 1);
                        b = 58 + Math.round(tuft * 14f) + (n >> 2);
                        h = 0.25f + tuft * 0.65f + (n / 64f);
                        ao = 0.65f + tuft * 0.35f;
                        rough = 0.84f - tuft * 0.12f;
                        normalStrength = 3.0f;
                        break;
                    }
                    case SNOW: {
                        float drift = fbm(u, v, 4, 3, seed + 29);
                        r = 224 + Math.round(drift * 24f);
                        g = 232 + Math.round(drift * 20f);
                        b = 242 + Math.round(drift * 14f);
                        h = 0.38f + drift * 0.52f;
                        ao = 0.84f + drift * 0.16f;
                        // Sparkling low-roughness ice flecks
                        rough = (n > 13) ? 0.16f : 0.62f + grain * 0.20f;
                        normalStrength = 2.0f;
                        break;
                    }
                    case ASPHALT: {
                        boolean lane = (x > half - 3 && x < half + 3 && yModHalf < (half * 2 / 3));
                        if (lane) {
                            r = 206; g = 182; b = 104;
                            h = 0.62f + grain * 0.15f;
                            ao = 0.96f;
                            rough = 0.58f;
                        } else {
                            int base = 76 + Math.round(grain * 32f) + (n >> 1);
                            r = base; g = base + 2; b = base + 5;
                            h = 0.42f + grain * 0.45f + (n / 90f);
                            ao = 0.72f + fbmVal * 0.24f;
                            // Damp specular puddles driven by low-frequency FBM noise!
                            rough = (fbmVal < 0.36f) ? 0.18f : 0.82f + grain * 0.14f;
                        }
                        normalStrength = 2.8f;
                        break;
                    }
                    case RUST: {
                        float patch = fbm(u, v, 4, 3, seed + 19);
                        boolean bareMetal = patch > 0.62f;
                        r = 148 + Math.round((patch - 0.5f) * 60f) + (n >> 2);
                        g = 94 + Math.round((bareMetal ? 32f : 0f)) + (n >> 2);
                        b = 72 + Math.round((bareMetal ? 40f : 0f)) + (n >> 2);
                        h = bareMetal ? 0.66f : 0.38f + grain * 0.42f;
                        ao = 0.62f + patch * 0.34f;
                        rough = bareMetal ? 0.34f : 0.90f;
                        metal = bareMetal ? 0.82f : 0.12f;
                        normalStrength = 3.4f;
                        break;
                    }
                    case FOLIAGE: {
                        float leaf = fbm(u, v, 8, 3, seed + 7);
                        r = 54 + Math.round(leaf * 28f);
                        g = 108 + Math.round(leaf * 52f);
                        b = 46 + Math.round(leaf * 18f);
                        h = 0.18f + leaf * 0.82f;
                        ao = 0.50f + leaf * 0.50f;
                        rough = 0.58f + grain * 0.20f;
                        normalStrength = 3.6f;
                        break;
                    }
                    case WATER: {
                        float w1 = (float) Math.sin((u * 6f + v * 4f + grain * 1.1f) * 6.283f);
                        float w2 = (float) Math.cos((u * 4f - v * 7f - grain * 0.9f) * 6.283f);
                        float rip = (w1 + w2) * 0.5f;
                        r = 38 + Math.round(rip * 14f);
                        g = 114 + Math.round(rip * 20f);
                        b = 174 + Math.round(rip * 22f);
                        h = 0.5f + rip * 0.38f;
                        ao = 0.95f;
                        rough = 0.08f;
                        normalStrength = 2.6f;
                        break;
                    }
                    case CRATE: {
                        boolean border = x < 5 || y < 5 || x >= s - 5 || y >= s - 5;
                        boolean diag = Math.abs(x - y) < 4;
                        if (border || diag) {
                            r = 92 + (n >> 2); g = 76 + (n >> 2); b = 48 + (n >> 2);
                            h = 0.88f + grain * 0.15f;
                            ao = 0.82f;
                            rough = 0.72f;
                        } else {
                            r = 138 + Math.round(grain * 28f); g = 118 + Math.round(grain * 24f); b = 78 + Math.round(grain * 18f);
                            h = 0.42f + grain * 0.26f;
                            ao = 0.70f + fbmVal * 0.22f;
                            rough = 0.84f;
                        }
                        normalStrength = 3.8f;
                        break;
                    }
                    case GLASS: {
                        boolean mullion = (x % half < 3) || (yModHalf < 3);
                        if (mullion) {
                            r = 46; g = 56; b = 68;
                            h = 0.92f;
                            ao = 0.75f;
                            rough = 0.36f;
                            metal = 0.78f;
                        } else {
                            int sheen = ((x + y) * 40) / (s * 2);
                            r = 104 + sheen; g = 148 + sheen; b = 188 + sheen;
                            h = 0.40f + grain * 0.05f;
                            ao = 0.98f;
                            rough = 0.08f;
                            metal = 0.12f;
                        }
                        normalStrength = 3.0f;
                        break;
                    }
                }
                int idx = rowOff + x;
                height[idx] = clamp01(h);
                albedoPx[idx] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                ormPx[idx] = 0xFF000000
                        | (clamp255(Math.round(ao * 255f)) << 16)
                        | (clamp255(Math.round(rough * 255f)) << 8)
                        | clamp255(Math.round(metal * 255f));
            }
        }

        Bitmap albedoBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        albedoBmp.setPixels(albedoPx, 0, s, 0, 0, s, s);
        Bitmap ormBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        ormBmp.setPixels(ormPx, 0, s, 0, 0, s, s);
        Bitmap normalBmp = generateNormalFromHeight(height, s, normalStrength);
        return new PendingTriplet(mat, null, albedoBmp, normalBmp, ormBmp, gen);
    }

    private PendingTriplet generateModelTriplet(ModelMaterial mm, int s, int gen) {
        int[] albedoPx = new int[s * s];
        int[] ormPx = new int[s * s];
        float[] height = new float[s * s];

        int seed = 701 + mm.ordinal() * 131;
        int half = s >> 1;
        int quarter = Math.max(4, s >> 2);
        float invS = 1f / s;
        float normalStrength = 3.4f;

        for (int y = 0; y < s; y++) {
            int rowOff = y * s;
            float v = y * invS;
            for (int x = 0; x < s; x++) {
                float u = x * invS;
                int n = fastNoise(x, y, seed);
                float fbmVal = fbm(u, v, 6, 2, seed);
                float grain = fbmVal - 0.5f;

                int r = 200, g = 200, b = 200;
                float h = 0.5f;
                float ao = 0.94f;
                float rough = 0.45f;
                float metal = 0.0f;

                switch (mm) {
                    case GUN_METAL: {
                        float brush = tileNoise(u * 4f, v * 36f, 36, seed + 3) - 0.5f;
                        boolean groove = (y % half < 2) || (x % (s - 1) == 0);
                        boolean railSlot = (y > quarter && y < quarter + 6) && ((x / 8) % 2 == 0);
                        boolean screw = ((x % quarter >= 4 && x % quarter <= 7) && (y % quarter >= 4 && y % quarter <= 7))
                                && (x % quarter == 5 || y % quarter == 5);
                        int base = groove ? 116 : (railSlot ? 140 : (screw ? 242 : 206 + Math.round(brush * 26f) + (n >> 2)));
                        r = base - 2; g = base; b = base + 5;
                        h = groove ? 0.06f : (railSlot ? 0.25f : (screw ? 0.98f : 0.65f + brush * 0.14f));
                        ao = groove ? 0.36f : (railSlot ? 0.62f : 0.96f);
                        rough = groove ? 0.78f : (screw ? 0.18f : 0.26f + brush * 0.16f + grain * 0.08f);
                        metal = 0.92f;
                        normalStrength = 3.8f;
                        break;
                    }
                    case GUN_GRIP: {
                        int d1 = (x + y) & 15;
                        int d2 = (x - y + 256) & 15;
                        boolean valley = (d1 < 3) || (d2 < 3);
                        int base = valley ? 90 : 186 + (n >> 1);
                        r = base; g = base + 2; b = base + 4;
                        h = valley ? 0.12f : 0.88f + grain * 0.18f;
                        ao = valley ? 0.38f : 0.96f;
                        rough = valley ? 0.96f : 0.74f + grain * 0.14f;
                        metal = 0.04f;
                        normalStrength = 4.5f;
                        break;
                    }
                    case ARMOR_CAMO: {
                        int cell = fastNoise(x >> 3, y >> 3, seed + 17);
                        int weave = ((x + y) & 3) == 0 ? 12 : -6;
                        int shade = cell > 6 ? 24 : (cell < -6 ? -26 : 0);
                        int seam = (y % half < 2) ? -34 : 0;
                        int base = 192 + shade + weave + seam + (n >> 2);
                        r = base - 2; g = base + 2; b = base - 4;
                        h = (y % half < 2) ? 0.08f : 0.56f + (weave > 0 ? 0.22f : -0.10f) + grain * 0.2f;
                        ao = (y % half < 2) ? 0.38f : 0.86f + (weave > 0 ? 0.12f : 0f);
                        rough = shade > 0 ? 0.52f : 0.72f + grain * 0.16f;
                        metal = 0.12f;
                        normalStrength = 3.2f;
                        break;
                    }
                    case CARBON_FIBER: {
                        int tx = (x >> 2) + (y >> 2);
                        int ty = (y >> 2);
                        boolean light = ((tx + (ty & 1)) & 1) == 0;
                        int sheen = ((x & 3) == 1 || (y & 3) == 1) ? 18 : 0;
                        int base = (light ? 168 : 108) + sheen + (n >> 2);
                        r = base; g = base + 2; b = base + 6;
                        h = light ? 0.78f : 0.34f;
                        ao = light ? 0.96f : 0.68f;
                        rough = light ? 0.20f : 0.34f;
                        metal = 0.45f;
                        normalStrength = 3.6f;
                        break;
                    }
                    case HAZARD_STEEL: {
                        boolean band = (y >= s - quarter) && (y < s - 3);
                        if (band) {
                            boolean stripe = ((x + y) & 31) < 16;
                            if (stripe) { r = 235; g = 180; b = 38; }
                            else { r = 42; g = 46; b = 52; }
                            h = 0.62f + grain * 0.12f;
                            ao = 0.92f;
                            rough = stripe ? 0.32f : 0.68f;
                            metal = stripe ? 0.15f : 0.72f;
                        } else {
                            boolean seam = (x % half < 2) || (y % half < 2);
                            boolean rivet = (x % quarter >= 3 && x % quarter <= 5) && (y % quarter >= 3 && y % quarter <= 5);
                            int base = seam ? 92 : (rivet ? 240 : 178 + Math.round(grain * 26f));
                            r = base; g = base + 2; b = base + 4;
                            h = seam ? 0.08f : (rivet ? 0.98f : 0.62f + grain * 0.16f);
                            ao = seam ? 0.36f : (rivet ? 0.98f : 0.92f);
                            rough = seam ? 0.85f : (rivet ? 0.18f : 0.34f + grain * 0.18f);
                            metal = seam ? 0.32f : 0.88f;
                        }
                        normalStrength = 3.6f;
                        break;
                    }
                }
                int idx = rowOff + x;
                height[idx] = clamp01(h);
                albedoPx[idx] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
                ormPx[idx] = 0xFF000000
                        | (clamp255(Math.round(ao * 255f)) << 16)
                        | (clamp255(Math.round(rough * 255f)) << 8)
                        | clamp255(Math.round(metal * 255f));
            }
        }

        Bitmap albedoBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        albedoBmp.setPixels(albedoPx, 0, s, 0, 0, s, s);
        Bitmap ormBmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        ormBmp.setPixels(ormPx, 0, s, 0, 0, s, s);
        Bitmap normalBmp = generateNormalFromHeight(height, s, normalStrength);
        return new PendingTriplet(null, mm, albedoBmp, normalBmp, ormBmp, gen);
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
