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

public class TextureLibrary {
    public enum ModelMaterial {
        GUN_METAL, GUN_GRIP, ARMOR_CAMO, CARBON_FIBER, HAZARD_STEEL
    }

    private static class PendingTex {
        final MaterialType mat;
        final ModelMaterial modelMat;
        final Bitmap bitmap;
        final int generation;

        PendingTex(MaterialType mat, ModelMaterial modelMat, Bitmap bitmap, int generation) {
            this.mat = mat;
            this.modelMat = modelMat;
            this.bitmap = bitmap;
            this.generation = generation;
        }
    }

    private final Map<MaterialType, Integer> materialTextures = new EnumMap<>(MaterialType.class);
    private final Map<ModelMaterial, Integer> modelTextures = new EnumMap<>(ModelMaterial.class);
    private final ConcurrentLinkedQueue<PendingTex> pendingUploads = new ConcurrentLinkedQueue<>();
    private final AtomicInteger generationCounter = new AtomicInteger(0);

    private int whiteTex = 0;
    private int shadowBlobTex = 0;
    private int glowTex = 0;
    private int builtSize = 128;

    public void build(int requestedSize) {
        release();
        final int gen = generationCounter.incrementAndGet();
        this.builtSize = Math.max(64, Math.min(128, requestedSize));

        // Ultra-fast base textures (< 3ms) so the very first GL frame commits immediately
        // and SurfaceSyncGroup never hits the 1000ms timeout.
        whiteTex = uploadBitmap(createSolidBitmap(2, 255, 255, 255, 255), false);
        shadowBlobTex = uploadBitmap(createRadialBitmap(32, 0, 0, 0, 175, 2.2f), false);
        glowTex = uploadBitmap(createRadialBitmap(32, 255, 240, 190, 255, 1.8f), false);

        for (MaterialType mat : MaterialType.values()) {
            materialTextures.put(mat, whiteTex);
        }
        for (ModelMaterial mm : ModelMaterial.values()) {
            modelTextures.put(mm, whiteTex);
        }

        final int size = this.builtSize;
        Thread worker = new Thread(() -> {
            try {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                Thread.sleep(600);
            } catch (InterruptedException e) {
                return;
            }
            // Queue high-priority weapon & character model textures FIRST so player's gun looks crisp immediately
            for (ModelMaterial mm : ModelMaterial.values()) {
                if (generationCounter.get() != gen) return;
                Bitmap bmp = generateModelBitmapFast(mm, Math.max(128, size));
                if (generationCounter.get() != gen) {
                    bmp.recycle();
                    return;
                }
                pendingUploads.add(new PendingTex(null, mm, bmp, gen));
            }
            for (MaterialType mat : MaterialType.values()) {
                if (generationCounter.get() != gen) return;
                Bitmap bmp = generateMaterialBitmapFast(mat, size);
                if (generationCounter.get() != gen) {
                    bmp.recycle();
                    return;
                }
                pendingUploads.add(new PendingTex(mat, null, bmp, gen));
            }
        }, "TexGenWorker");
        worker.setDaemon(true);
        worker.start();
    }

    /** Called inside onDrawFrame on the GL thread to stream textures without stalling startup. */
    public void uploadPending(int maxPerFrame) {
        int currentGen = generationCounter.get();
        int uploaded = 0;
        while (uploaded < maxPerFrame) {
            PendingTex pt = pendingUploads.poll();
            if (pt == null) break;
            if (pt.generation != currentGen) {
                pt.bitmap.recycle();
                continue;
            }
            int newId = uploadBitmap(pt.bitmap, true);
            pt.bitmap.recycle();
            if (pt.modelMat != null) {
                int oldId = modelTextures.get(pt.modelMat) != null ? modelTextures.get(pt.modelMat) : 0;
                modelTextures.put(pt.modelMat, newId);
                if (oldId != 0 && oldId != whiteTex) GLES20.glDeleteTextures(1, new int[]{oldId}, 0);
            } else if (pt.mat != null) {
                int oldId = materialTextures.get(pt.mat) != null ? materialTextures.get(pt.mat) : 0;
                materialTextures.put(pt.mat, newId);
                if (oldId != 0 && oldId != whiteTex) GLES20.glDeleteTextures(1, new int[]{oldId}, 0);
            }
            uploaded++;
        }
    }

    public int get(MaterialType mat) {
        Integer id = materialTextures.get(mat);
        return id != null && id != 0 ? id : whiteTex;
    }

    public int getModel(ModelMaterial mm) {
        Integer id = modelTextures.get(mm);
        return id != null && id != 0 ? id : whiteTex;
    }

    public int getWhite() { return whiteTex; }
    public int getShadowBlob() { return shadowBlobTex; }
    public int getGlow() { return glowTex; }

    public void release() {
        generationCounter.incrementAndGet();
        PendingTex pt;
        while ((pt = pendingUploads.poll()) != null) {
            pt.bitmap.recycle();
        }
        int[] ids = new int[materialTextures.size() + modelTextures.size() + 3];
        int k = 0;
        for (int id : materialTextures.values()) {
            if (id != 0 && id != whiteTex) ids[k++] = id;
        }
        for (int id : modelTextures.values()) {
            if (id != 0 && id != whiteTex) ids[k++] = id;
        }
        if (whiteTex != 0) ids[k++] = whiteTex;
        if (shadowBlobTex != 0) ids[k++] = shadowBlobTex;
        if (glowTex != 0) ids[k++] = glowTex;
        if (k > 0) GLES20.glDeleteTextures(k, ids, 0);
        materialTextures.clear();
        modelTextures.clear();
        whiteTex = shadowBlobTex = glowTex = 0;
    }

    private int uploadBitmap(Bitmap bmp, boolean repeat) {
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                repeat ? GLES20.GL_LINEAR_MIPMAP_LINEAR : GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        int wrap = repeat ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
        if (repeat) {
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

    private Bitmap generateMaterialBitmapFast(MaterialType mat, int s) {
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[s * s];
        int half = s >> 1;
        int quarter = Math.max(4, s >> 2);
        int sixth = Math.max(4, s / 6);
        int seed = mat.ordinal() * 97 + 13;

        for (int y = 0; y < s; y++) {
            int rowOff = y * s;
            int yModHalf = y % half;
            int yModQuarter = y % quarter;
            int yModSixth = y % sixth;
            int yDivQuarter = y / quarter;
            int yDivSixth = y / sixth;

            for (int x = 0; x < s; x++) {
                int n = fastNoise(x, y, seed);
                int r = 140, g = 140, b = 140;

                switch (mat) {
                    case CONCRETE: {
                        boolean seam = (x % half < 2) || (yModHalf < 2);
                        int base = seam ? 116 : 160 + (n >> 1);
                        r = base; g = base + 1; b = base + 4;
                        break;
                    }
                    case METAL: {
                        boolean panel = (x % half < 2) || (yModHalf < 2);
                        boolean rivet = (x % quarter >= 2 && x % quarter <= 4) && (yModQuarter >= 2 && yModQuarter <= 4);
                        int brush = ((y & 3) == 0 ? 5 : -3) + (n >> 2);
                        int base = panel ? 86 : (rivet ? 198 : 146 + brush);
                        r = base - 4; g = base; b = base + 8;
                        break;
                    }
                    case WOOD: {
                        boolean seam = (yModQuarter < 2);
                        int stripe = ((y + ((x + yDivQuarter * 11) & 15)) & 7) * 3 - 9;
                        int base = seam ? 64 : 138 + stripe + (n >> 2);
                        r = base + 22; g = base - 2; b = base - 32;
                        break;
                    }
                    case STONE: {
                        int off = (yDivQuarter & 1) * quarter;
                        boolean mortar = (yModQuarter < 2) || ((x + off) % half < 2);
                        int tone = (((yDivQuarter * 7) + ((x + off) / half) * 13) & 3) * 8;
                        int base = mortar ? 102 : 152 + tone + (n >> 1);
                        r = base + 4; g = base; b = base - 6;
                        break;
                    }
                    case BRICK: {
                        int off = (yDivSixth & 1) * quarter;
                        boolean mortar = (yModSixth < 2) || ((x + off) % half < 2);
                        if (mortar) {
                            r = 166; g = 158; b = 148;
                        } else {
                            int vary = (((yDivSixth * 11) + ((x + off) / half) * 5) & 3) * 9;
                            r = 156 + vary + (n >> 1);
                            g = 86 + (vary >> 1) + (n >> 2);
                            b = 68 + (n >> 2);
                        }
                        break;
                    }
                    case SAND: {
                        int ripple = ((x + (y >> 1)) & 15) - 7;
                        r = 204 + ripple + (n >> 1);
                        g = 186 + ripple + (n >> 1);
                        b = 148 + (n >> 1);
                        break;
                    }
                    case GRASS: {
                        int tuft = fastNoise(x >> 1, y >> 1, seed + 5);
                        r = 78 + (n >> 1);
                        g = 128 + tuft + (n >> 1);
                        b = 60 + (n >> 2);
                        break;
                    }
                    case SNOW: {
                        int drift = (((x >> 2) ^ (y >> 2)) & 3) * 3;
                        r = 228 + drift + (n >> 2);
                        g = 235 + drift + (n >> 2);
                        b = 244 + drift;
                        break;
                    }
                    case ASPHALT: {
                        boolean lane = (x > half - 3 && x < half + 3 && yModHalf < (half * 2 / 3));
                        if (lane) {
                            r = 206; g = 182; b = 104;
                        } else {
                            int base = 78 + n;
                            r = base; g = base + 2; b = base + 5;
                        }
                        break;
                    }
                    case RUST: {
                        int patch = fastNoise(x >> 2, y >> 2, seed + 19) * 2;
                        r = 148 + (patch >> 1) + (n >> 1);
                        g = 96 + (patch > 0 ? patch >> 2 : 0) + (n >> 2);
                        b = 76 + (n >> 2);
                        break;
                    }
                    case FOLIAGE: {
                        int leaf = fastNoise(x >> 1, y >> 1, seed + 7);
                        r = 56 + (leaf >> 1) + (n >> 2);
                        g = 114 + leaf + (n >> 1);
                        b = 48 + (n >> 2);
                        break;
                    }
                    case WATER: {
                        int rip = (((x >> 1) + (y >> 2)) & 15) - 7;
                        r = 44 + (rip >> 1);
                        g = 118 + rip;
                        b = 172 + rip;
                        break;
                    }
                    case CRATE: {
                        boolean border = x < 5 || y < 5 || x >= s - 5 || y >= s - 5;
                        boolean diag = Math.abs(x - y) < 4;
                        if (border || diag) {
                            r = 96 + (n >> 2); g = 80 + (n >> 2); b = 52 + (n >> 2);
                        } else {
                            r = 138 + (n >> 1); g = 118 + (n >> 1); b = 78 + (n >> 1);
                        }
                        break;
                    }
                    case GLASS: {
                        boolean mullion = (x % half < 3) || (yModHalf < 3);
                        if (mullion) {
                            r = 46; g = 56; b = 68;
                        } else {
                            int sheen = ((x + y) * 40) / (s * 2);
                            r = 104 + sheen; g = 148 + sheen; b = 188 + sheen;
                        }
                        break;
                    }
                }
                pixels[rowOff + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
            }
        }
        bmp.setPixels(pixels, 0, s, 0, 0, s, s);
        return bmp;
    }

    private Bitmap generateModelBitmapFast(ModelMaterial mm, int s) {
        Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[s * s];
        int seed = 701 + mm.ordinal() * 131;
        int half = s >> 1;
        int quarter = Math.max(4, s >> 2);

        for (int y = 0; y < s; y++) {
            int rowOff = y * s;
            for (int x = 0; x < s; x++) {
                int n = fastNoise(x, y, seed);
                int r = 200, g = 200, b = 200;

                switch (mm) {
                    case GUN_METAL: {
                        // Crisp brushed anodized steel with machined receiver lines & tiny hex screws
                        int brush = fastNoise(x >> 2, y, seed + 3);
                        boolean groove = (y % half < 2) || (x % (s - 1) == 0);
                        boolean railSlot = (y > quarter && y < quarter + 6) && ((x / 8) % 2 == 0);
                        boolean screw = ((x % quarter >= 4 && x % quarter <= 7) && (y % quarter >= 4 && y % quarter <= 7))
                                && (x % quarter == 5 || y % quarter == 5);
                        int base = groove ? 120 : (railSlot ? 142 : (screw ? 238 : 206 + (brush >> 1) + (n >> 2)));
                        r = base - 2;
                        g = base;
                        b = base + 5;
                        break;
                    }
                    case GUN_GRIP: {
                        // High-contrast tactical diamond knurling / polymer stippling
                        int d1 = (x + y) & 15;
                        int d2 = (x - y + 256) & 15;
                        boolean valley = (d1 < 3) || (d2 < 3);
                        int base = valley ? 92 : 186 + (n >> 1);
                        r = base;
                        g = base + 2;
                        b = base + 4;
                        break;
                    }
                    case ARMOR_CAMO: {
                        // Ballistic weave + subtle digital tactical camo pattern for suits, chests & helmets
                        int cell = fastNoise(x >> 3, y >> 3, seed + 17);
                        int weave = ((x + y) & 3) == 0 ? 12 : -6;
                        int shade = cell > 6 ? 24 : (cell < -6 ? -26 : 0);
                        int seam = (y % half < 2) ? -34 : 0;
                        int base = 192 + shade + weave + seam + (n >> 2);
                        r = base - 2;
                        g = base + 2;
                        b = base - 4;
                        break;
                    }
                    case CARBON_FIBER: {
                        // Classic 2x2 diagonal twill carbon weave for optics, suppressors & backpacks
                        int tx = (x >> 2) + (y >> 2);
                        int ty = (y >> 2);
                        boolean light = ((tx + (ty & 1)) & 1) == 0;
                        int sheen = ((x & 3) == 1 || (y & 3) == 1) ? 18 : 0;
                        int base = (light ? 168 : 108) + sheen + (n >> 2);
                        r = base;
                        g = base + 2;
                        b = base + 6;
                        break;
                    }
                    case HAZARD_STEEL: {
                        // Industrial riveted plate with diagonal amber/dark chevron band
                        boolean band = (y >= s - quarter) && (y < s - 3);
                        if (band) {
                            boolean stripe = ((x + y) & 31) < 16;
                            if (stripe) { r = 235; g = 180; b = 38; }
                            else { r = 42; g = 46; b = 52; }
                        } else {
                            boolean seam = (x % half < 2) || (y % half < 2);
                            boolean rivet = (x % quarter >= 3 && x % quarter <= 5) && (y % quarter >= 3 && y % quarter <= 5);
                            int base = seam ? 94 : (rivet ? 236 : 178 + (n >> 1));
                            r = base;
                            g = base + 2;
                            b = base + 4;
                        }
                        break;
                    }
                }
                pixels[rowOff + x] = 0xFF000000 | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
            }
        }
        bmp.setPixels(pixels, 0, s, 0, 0, s, s);
        return bmp;
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
