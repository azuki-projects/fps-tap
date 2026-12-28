package com.tap.fps.engine;

import android.opengl.GLES20;
import android.util.Log;

/**
 * Physically Based Rendering (PBR) OpenGL ES 2.0 Shader:
 * - Procedural micro-detail noise
 * - Analytic TBN Normal Mapping
 * - Packed ORM Map (R=Ambient Occlusion, G=Roughness, B=Metalness)
 * - Dual-lobe GGX Specular + Clearcoat Fresnel
 * - 9-tap PCF Soft Directional Shadow Mapping (RGB-packed depth)
 * - Mirrored Planar Reflections with Schlick Fresnel
 * - Height-based Volumetric Fog + Henyey-Greenstein sun-shaft scattering
 * - Inline ACES Filmic Tone Mapping fallback when rendering directly without post-process FBO
 */
public class ShaderProgram {
    private static final String TAG = "ShaderProgram";

    private static final String VS_PBR =
            "uniform mat4 uMVP;\n" +
            "uniform mat4 uModel;\n" +
            "uniform mat4 uLightVP;\n" +
            "uniform vec2 uUvScale;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "attribute vec2 aUv;\n" +
            "varying vec3 vWorldPos;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec2 vUv;\n" +
            "varying vec4 vLightPos;\n" +
            "void main() {\n" +
            "  vec4 wp = uModel * vec4(aPos, 1.0);\n" +
            "  vWorldPos = wp.xyz;\n" +
            "  vNormal = normalize((uModel * vec4(aNormal, 0.0)).xyz);\n" +
            "  vUv = aUv * uUvScale;\n" +
            "  vLightPos = uLightVP * wp;\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String FS_PBR =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform sampler2D uNormalTex;\n" +
            "uniform sampler2D uOrmTex;\n" +
            "uniform sampler2D uShadowTex;\n" +
            "uniform sampler2D uReflectTex;\n" +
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
            "uniform float uNormalStrength;\n" +
            "uniform float uRoughnessScale;\n" +
            "uniform float uMetalnessBias;\n" +
            "uniform float uClearcoat;\n" +
            "uniform float uClearcoatRough;\n" +
            "uniform float uReflectStrength;\n" +
            "uniform float uShadowsEnabled;\n" +
            "uniform float uShadowSoftness;\n" +
            "uniform float uNoiseStrength;\n" +
            "uniform float uAoStrength;\n" +
            "uniform float uAcesEnabled;\n" +
            "uniform float uExposure;\n" +
            "uniform float uLinearOutput;\n" +
            "uniform vec2 uScreenSize;\n" +
            "varying vec3 vWorldPos;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec2 vUv;\n" +
            "varying vec4 vLightPos;\n" +
            "\n" +
            "float hash21(vec2 p) {\n" +
            "  p = fract(p * vec2(123.34, 456.21));\n" +
            "  p += dot(p, p + 45.32);\n" +
            "  return fract(p.x * p.y);\n" +
            "}\n" +
            "float procNoise(vec2 p) {\n" +
            "  vec2 i = floor(p);\n" +
            "  vec2 f = fract(p);\n" +
            "  f = f * f * (3.0 - 2.0 * f);\n" +
            "  float a = hash21(i);\n" +
            "  float b = hash21(i + vec2(1.0, 0.0));\n" +
            "  float c = hash21(i + vec2(0.0, 1.0));\n" +
            "  float d = hash21(i + vec2(1.0, 1.0));\n" +
            "  return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);\n" +
            "}\n" +
            "float unpackDepth(vec3 rgb) {\n" +
            "  return dot(rgb, vec3(1.0, 1.0 / 255.0, 1.0 / 65025.0));\n" +
            "}\n" +
            "float sampleSoftShadow(vec4 lightPos, float ndl) {\n" +
            "  vec3 proj = lightPos.xyz / max(lightPos.w, 0.0001);\n" +
            "  proj = proj * 0.5 + 0.5;\n" +
            "  if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) return 1.0;\n" +
            "  float bias = max(0.0045 * (1.0 - ndl), 0.0018);\n" +
            "  float texel = 1.0 / 512.0;\n" +
            "  float lit = 0.0;\n" +
            "  for (int x = -1; x <= 1; x++) {\n" +
            "    for (int y = -1; y <= 1; y++) {\n" +
            "      float d = unpackDepth(texture2D(uShadowTex, proj.xy + vec2(float(x), float(y)) * texel * uShadowSoftness).rgb);\n" +
            "      lit += (proj.z - bias <= d) ? 1.0 : 0.18;\n" +
            "    }\n" +
            "  }\n" +
            "  return lit / 9.0;\n" +
            "}\n" +
            "float ggxNdf(float ndh, float rough) {\n" +
            "  float a = max(0.045, rough * rough);\n" +
            "  float a2 = a * a;\n" +
            "  float denom = ndh * ndh * (a2 - 1.0) + 1.0;\n" +
            "  return a2 / max(3.14159 * denom * denom, 0.0005);\n" +
            "}\n" +
            "vec3 acesFilmic(vec3 x) {\n" +
            "  return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);\n" +
            "}\n" +
            "void main() {\n" +
            "  vec4 texCol = texture2D(uTex, vUv) * uTint;\n" +
            "  if (uUnlit > 0.5) {\n" +
            "    vec3 uCol = texCol.rgb + uEmissive * 1.6;\n" +
            "    if (uLinearOutput < 0.5) {\n" +
            "      vec3 expCol = uCol * uExposure;\n" +
            "      uCol = (uAcesEnabled > 0.5) ? acesFilmic(expCol) : clamp(expCol, 0.0, 1.0);\n" +
            "      uCol = pow(max(uCol, vec3(0.0)), vec3(0.4545));\n" +
            "    }\n" +
            "    gl_FragColor = vec4(uCol, texCol.a);\n" +
            "    return;\n" +
            "  }\n" +
            "  // Subtle world-space procedural micro-detail noise so surfaces stay crisp close-up\n" +
            "  float micro = (procNoise(vUv * 12.0 + vWorldPos.xz * 0.45) * 0.12 - 0.06) * uNoiseStrength;\n" +
            "  vec3 albedo = clamp(texCol.rgb * (1.0 + micro), 0.0, 1.0);\n" +
            "  // Analytic orthonormal TBN normal mapping (no extension needed on ES 2.0)\n" +
            "  vec3 geomN = normalize(vNormal);\n" +
            "  vec3 upRef = abs(geomN.y) < 0.99 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);\n" +
            "  vec3 T = normalize(cross(upRef, geomN));\n" +
            "  vec3 B = cross(geomN, T);\n" +
            "  vec3 nMap = texture2D(uNormalTex, vUv).xyz * 2.0 - 1.0;\n" +
            "  nMap.xy *= uNormalStrength;\n" +
            "  vec3 N = normalize(T * nMap.x + B * nMap.y + geomN * max(0.01, nMap.z));\n" +
            "  // Packed ORM map: R=Ambient Occlusion, G=Roughness, B=Metalness\n" +
            "  vec3 orm = texture2D(uOrmTex, vUv).rgb;\n" +
            "  float ao = mix(1.0, mix(0.32, 1.0, orm.r), clamp(uAoStrength, 0.0, 2.0));\n" +
            "  float rough = clamp(orm.g * uRoughnessScale, 0.06, 1.0);\n" +
            "  float metal = clamp(max(orm.b, uMetalnessBias), 0.0, 1.0);\n" +
            "  vec3 L = normalize(uSunDir);\n" +
            "  vec3 V = normalize(uCameraPos - vWorldPos);\n" +
            "  vec3 H = normalize(L + V);\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  float ndv = max(dot(N, V), 0.02);\n" +
            "  float ndh = max(dot(N, H), 0.0);\n" +
            "  float hdv = max(dot(H, V), 0.0);\n" +
            "  // Soft directional PCF shadow\n" +
            "  float shadow = (uShadowsEnabled > 0.5) ? sampleSoftShadow(vLightPos, ndl) : 1.0;\n" +
            "  // PBR Diffuse + GGX Specular BRDF\n" +
            "  vec3 F0 = mix(vec3(0.04), albedo, metal);\n" +
            "  vec3 fresnel = F0 + (1.0 - F0) * pow(1.0 - hdv, 5.0);\n" +
            "  float ndf = ggxNdf(ndh, rough);\n" +
            "  float k = (rough + 1.0) * (rough + 1.0) * 0.125;\n" +
            "  float gV = ndv / (ndv * (1.0 - k) + k);\n" +
            "  float gL = ndl / (ndl * (1.0 - k) + k);\n" +
            "  vec3 spec = (ndf * gV * gL * fresnel) / max(4.0 * ndv * max(ndl, 0.01), 0.08);\n" +
            "  spec = min(spec * (0.45 + uSpecStrength * 1.4), vec3(3.2));\n" +
            "  // Clearcoat secondary glossy dielectric lobe\n" +
            "  float ccD = ggxNdf(ndh, uClearcoatRough);\n" +
            "  float ccF = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);\n" +
            "  float ccSpec = min(ccD * ccF * 0.28 * uClearcoat * ndl, 2.2);\n" +
            "  // Ambient + ground-contact AO darkening\n" +
            "  float hemi = N.y * 0.5 + 0.5;\n" +
            "  float groundAo = mix(1.0, clamp(0.60 + 0.40 * min(vWorldPos.y * 0.7, 1.0), 0.60, 1.0), clamp(uAoStrength, 0.0, 1.5));\n" +
            "  vec3 amb = uAmbient * mix(0.50, 1.22, hemi) * ao * groundAo;\n" +
            "  vec3 kD = (vec3(1.0) - fresnel) * (1.0 - metal);\n" +
            "  vec3 col = albedo * (amb + kD * uSunColor * ndl * shadow * 1.08)\n" +
            "           + uSunColor * (spec + vec3(ccSpec)) * ndl * shadow\n" +
            "           + albedo * (pow(1.0 - ndv, 3.0) * uRimStrength * ao)\n" +
            "           + uEmissive * 1.45;\n" +
            "  // Planar Reflection blend with Schlick Fresnel\n" +
            "  if (uReflectStrength > 0.01) {\n" +
            "    vec2 screenUv = gl_FragCoord.xy / max(uScreenSize, vec2(1.0));\n" +
            "    vec2 reflUv = clamp(vec2(screenUv.x, 1.0 - screenUv.y) + nMap.xy * 0.014, 0.01, 0.99);\n" +
            "    vec3 refl = texture2D(uReflectTex, reflUv).rgb;\n" +
            "    float reflF = (0.12 + 0.88 * pow(1.0 - ndv, 4.0)) * uReflectStrength * (1.0 - rough * 0.55);\n" +
            "    col = mix(col, refl, clamp(reflF, 0.0, 0.72));\n" +
            "  }\n" +
            "  // Height-based Volumetric Fog + Henyey-Greenstein sun-shaft in-scattering\n" +
            "  float dist = length(uCameraPos - vWorldPos);\n" +
            "  float heightAtten = exp(-max(0.0, vWorldPos.y) * 0.065);\n" +
            "  float fog = 1.0 - exp(-dist * uFogDensity * (0.62 + 0.58 * heightAtten));\n" +
            "  vec3 viewRay = normalize(vWorldPos - uCameraPos);\n" +
            "  float cosTheta = max(dot(viewRay, L), 0.0);\n" +
            "  float g = 0.62;\n" +
            "  float hg = (1.0 - g * g) / pow(max(0.15, 1.0 + g * g - 2.0 * g * cosTheta), 1.5);\n" +
            "  vec3 volFogCol = uFogColor + uSunColor * clamp(hg * 0.14, 0.0, 0.45);\n" +
            "  col = mix(col, volFogCol, clamp(fog, 0.0, 0.92));\n" +
            "  // Output linear HDR-ish color for offscreen bloom/ACES pass, or inline ACES directly\n" +
            "  if (uLinearOutput < 0.5) {\n" +
            "    vec3 expCol = col * uExposure;\n" +
            "    col = (uAcesEnabled > 0.5) ? acesFilmic(expCol) : clamp(expCol, 0.0, 1.0);\n" +
            "    col = pow(max(col, vec3(0.0)), vec3(0.4545));\n" +
            "  }\n" +
            "  gl_FragColor = vec4(col, texCol.a);\n" +
            "}\n";

    public int programId = 0;
    public int aPos, aNormal, aUv;
    public int uMVP, uModel, uLightVP, uUvScale, uTex, uNormalTex, uOrmTex, uShadowTex, uReflectTex;
    public int uTint, uSunDir, uSunColor, uAmbient, uFogColor, uFogDensity;
    public int uCameraPos, uEmissive, uUnlit, uRimStrength, uSpecStrength;
    public int uNormalStrength, uRoughnessScale, uMetalnessBias, uClearcoat, uClearcoatRough;
    public int uReflectStrength, uShadowsEnabled, uShadowSoftness, uNoiseStrength, uAoStrength;
    public int uAcesEnabled, uExposure, uLinearOutput, uScreenSize;
    public boolean usingEs3 = false;

    public void compile(boolean preferEs3) {
        programId = linkProgram(VS_PBR, FS_PBR);
        usingEs3 = false;
        if (programId == 0) {
            throw new RuntimeException("Unable to compile PBR OpenGL shaders");
        }
        aPos = GLES20.glGetAttribLocation(programId, "aPos");
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal");
        aUv = GLES20.glGetAttribLocation(programId, "aUv");

        uMVP = GLES20.glGetUniformLocation(programId, "uMVP");
        uModel = GLES20.glGetUniformLocation(programId, "uModel");
        uLightVP = GLES20.glGetUniformLocation(programId, "uLightVP");
        uUvScale = GLES20.glGetUniformLocation(programId, "uUvScale");
        uTex = GLES20.glGetUniformLocation(programId, "uTex");
        uNormalTex = GLES20.glGetUniformLocation(programId, "uNormalTex");
        uOrmTex = GLES20.glGetUniformLocation(programId, "uOrmTex");
        uShadowTex = GLES20.glGetUniformLocation(programId, "uShadowTex");
        uReflectTex = GLES20.glGetUniformLocation(programId, "uReflectTex");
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
        uNormalStrength = GLES20.glGetUniformLocation(programId, "uNormalStrength");
        uRoughnessScale = GLES20.glGetUniformLocation(programId, "uRoughnessScale");
        uMetalnessBias = GLES20.glGetUniformLocation(programId, "uMetalnessBias");
        uClearcoat = GLES20.glGetUniformLocation(programId, "uClearcoat");
        uClearcoatRough = GLES20.glGetUniformLocation(programId, "uClearcoatRough");
        uReflectStrength = GLES20.glGetUniformLocation(programId, "uReflectStrength");
        uShadowsEnabled = GLES20.glGetUniformLocation(programId, "uShadowsEnabled");
        uShadowSoftness = GLES20.glGetUniformLocation(programId, "uShadowSoftness");
        uNoiseStrength = GLES20.glGetUniformLocation(programId, "uNoiseStrength");
        uAoStrength = GLES20.glGetUniformLocation(programId, "uAoStrength");
        uAcesEnabled = GLES20.glGetUniformLocation(programId, "uAcesEnabled");
        uExposure = GLES20.glGetUniformLocation(programId, "uExposure");
        uLinearOutput = GLES20.glGetUniformLocation(programId, "uLinearOutput");
        uScreenSize = GLES20.glGetUniformLocation(programId, "uScreenSize");
    }

    public static int linkProgram(String vsSrc, String fsSrc) {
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

    private static int compileShader(int type, String src) {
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
