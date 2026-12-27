package com.tap.fps.engine;

import android.opengl.GLES20;
import android.util.Log;

public class ShaderProgram {
    private static final String TAG = "ShaderProgram";

    private static final String VS_ES3 =
            "#version 300 es\n" +
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "uniform vec2 uUvScale;\n" +
            "in vec3 aPos;\n" +
            "in vec3 aNormal;\n" +
            "in vec2 aUv;\n" +
            "out vec3 vWorldPos;\n" +
            "out vec3 vNormal;\n" +
            "out vec2 vUv;\n" +
            "void main() {\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vWorldPos = wp.xyz;\n" +
            "  vNormal = normalize(mat3(uModel) * aNormal);\n" +
            "  vUv = aUv * uUvScale;\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String FS_ES3 =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uTint;\n" +
            "uniform vec3 uSunDir;\n" +
            "uniform vec3 uSunColor;\n" +
            "uniform vec3 uAmbient;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform float uFogDensity;\n" +
            "uniform vec3 uCameraPos;\n" +
            "uniform vec3 uEmissive;\n" +
            "uniform float uUnlit;\n" +
            "uniform float uRimStrength;\n" +
            "uniform float uSpecStrength;\n" +
            "in vec3 vWorldPos;\n" +
            "in vec3 vNormal;\n" +
            "in vec2 vUv;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "  vec4 texCol = texture(uTex, vUv) * uTint;\n" +
            "  if (uUnlit > 0.5) {\n" +
            "    fragColor = vec4(texCol.rgb + uEmissive, texCol.a);\n" +
            "    return;\n" +
            "  }\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 L = normalize(uSunDir);\n" +
            "  vec3 V = normalize(uCameraPos - vWorldPos);\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  float hemi = N.y * 0.5 + 0.5;\n" +
            "  vec3 amb = mix(uAmbient * 0.52, uAmbient * 1.15, hemi);\n" +
            "  vec3 H = normalize(L + V);\n" +
            "  float spec = pow(max(dot(N, H), 0.0), 28.0) * uSpecStrength * ndl;\n" +
            "  float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * uRimStrength;\n" +
            "  vec3 col = texCol.rgb * (amb + uSunColor * ndl * 0.96) + uSunColor * spec + texCol.rgb * rim + uEmissive;\n" +
            "  float dist = length(uCameraPos - vWorldPos);\n" +
            "  float fog = 1.0 - exp(-pow(dist * uFogDensity, 1.45));\n" +
            "  col = mix(col, uFogColor, clamp(fog, 0.0, 0.94));\n" +
            "  fragColor = vec4(col, texCol.a);\n" +
            "}\n";

    private static final String VS_ES2 =
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "uniform vec2 uUvScale;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec2 aUv;\n" +
            "varying vec3 vWorldPos;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec2 vUv;\n" +
            "void main() {\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vWorldPos = wp.xyz;\n" +
            "  vNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "  vUv = aUv * uUvScale;\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String FS_ES2 =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec4 uTint;\n" +
            "uniform vec3 uSunDir;\n" +
            "uniform vec3 uSunColor;\n" +
            "uniform vec3 uAmbient;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform float uFogDensity;\n" +
            "uniform vec3 uCameraPos;\n" +
            "uniform vec3 uEmissive;\n" +
            "uniform float uUnlit;\n" +
            "uniform float uRimStrength;\n" +
            "uniform float uSpecStrength;\n" +
            "varying vec3 vWorldPos;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec2 vUv;\n" +
            "void main() {\n" +
            "  vec4 texCol = texture2D(uTex, vUv) * uTint;\n" +
            "  if (uUnlit > 0.5) {\n" +
            "    gl_FragColor = vec4(texCol.rgb + uEmissive, texCol.a);\n" +
            "    return;\n" +
            "  }\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 L = normalize(uSunDir);\n" +
            "  vec3 V = normalize(uCameraPos - vWorldPos);\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  vec3 amb = uAmbient * (0.65 + 0.35 * (N.y * 0.5 + 0.5));\n" +
            "  vec3 H = normalize(L + V);\n" +
            "  float spec = pow(max(dot(N, H), 0.0), 20.0) * uSpecStrength * ndl;\n" +
            "  float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * uRimStrength;\n" +
            "  vec3 col = texCol.rgb * (amb + uSunColor * ndl * 0.92) + uSunColor * spec + texCol.rgb * rim + uEmissive;\n" +
            "  float dist = length(uCameraPos - vWorldPos);\n" +
            "  float fog = 1.0 - exp(-dist * uFogDensity);\n" +
            "  col = mix(col, uFogColor, clamp(fog, 0.0, 0.92));\n" +
            "  gl_FragColor = vec4(col, texCol.a);\n" +
            "}\n";

    public int programId = 0;
    public int aPos, aNormal, aUv;
    public int uMVP, uModel, uUvScale, uTex, uTint;
    public int uSunDir, uSunColor, uAmbient, uFogColor, uFogDensity;
    public int uCameraPos, uEmissive, uUnlit, uRimStrength, uSpecStrength;
    public boolean usingEs3 = false;

    public void compile(boolean preferEs3) {
        if (preferEs3) {
            int p = linkProgram(VS_ES3, FS_ES3);
            if (p != 0) {
                programId = p;
                usingEs3 = true;
            }
        }
        if (programId == 0) {
            programId = linkProgram(VS_ES2, FS_ES2);
            usingEs3 = false;
        }
        if (programId == 0) {
            throw new RuntimeException("Unable to compile OpenGL shaders");
        }
        aPos = GLES20.glGetAttribLocation(programId, "aPos");
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal");
        aUv = GLES20.glGetAttribLocation(programId, "aUv");

        uMVP = GLES20.glGetUniformLocation(programId, "uMVP");
        uModel = GLES20.glGetUniformLocation(programId, "uModel");
        uUvScale = GLES20.glGetUniformLocation(programId, "uUvScale");
        uTex = GLES20.glGetUniformLocation(programId, "uTex");
        uTint = GLES20.glGetUniformLocation(programId, "uTint");
        uSunDir = GLES20.glGetUniformLocation(programId, "uSunDir");
        uSunColor = GLES20.glGetUniformLocation(programId, "uSunColor");
        uAmbient = GLES20.glGetUniformLocation(programId, "uAmbient");
        uFogColor = GLES20.glGetUniformLocation(programId, "uFogColor");
        uFogDensity = GLES20.glGetUniformLocation(programId, "uFogDensity");
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos");
        uEmissive = GLES20.glGetUniformLocation(programId, "uEmissive");
        uUnlit = GLES20.glGetUniformLocation(programId, "uUnlit");
        uRimStrength = GLES20.glGetUniformLocation(programId, "uRimStrength");
        uSpecStrength = GLES20.glGetUniformLocation(programId, "uSpecStrength");
    }

    private int linkProgram(String vsSrc, String fsSrc) {
        int vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc);
        if (vs == 0) return 0;
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc);
        if (fs == 0) { GLES20.glDeleteShader(vs); return 0; }
        int prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, vs);
        GLES20.glAttachShader(prog, fs);
        GLES20.glLinkProgram(prog);
        int[] status = new int[1];
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        if (status[0] == 0) {
            Log.e(TAG, "Program link failed: " + GLES20.glGetProgramInfoLog(prog));
            GLES20.glDeleteProgram(prog);
            return 0;
        }
        return prog;
    }

    private int compileShader(int type, String src) {
        int sh = GLES20.glCreateShader(type);
        GLES20.glShaderSource(sh, src);
        GLES20.glCompileShader(sh);
        int[] status = new int[1];
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            Log.w(TAG, "Shader compile error: " + GLES20.glGetShaderInfoLog(sh));
            GLES20.glDeleteShader(sh);
            return 0;
        }
        return sh;
    }

    public void release() {
        if (programId != 0) {
            GLES20.glDeleteProgram(programId);
            programId = 0;
        }
    }
}
