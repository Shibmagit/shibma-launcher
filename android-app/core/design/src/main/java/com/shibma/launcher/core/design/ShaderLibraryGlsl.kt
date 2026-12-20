package com.shibma.launcher.core.design

/**
 * Pure OpenGL ES 2.0 procedural fragment shader library.
 * Strict ES 2.0 compliance (no ES 3 keywords, fixed tiny loop counts, mediump precision)
 * for broad compatibility from Mali-450 (Android 7.0) through modern 4K Smart TV GPUs.
 */
object ShaderLibraryGlsl {

    const val VERTEX_SHADER = """
        attribute vec2 aPosition;
        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """

    private const val HEADER = """
        precision mediump float;
        uniform vec2 uResolution;
        uniform float uTime;
        uniform vec3 uPrimary;
        uniform vec3 uSecondary;
        uniform vec2 uFocusPos;
        uniform vec3 uFocusColor;
        uniform float uIntensity;
        uniform float uDim;
        uniform float uDark;

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float noise2(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm3(vec2 p) {
            float v = 0.0;
            float a = 0.5;
            mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
            for (int i = 0; i < 3; i++) {
                v += a * noise2(p);
                p = rot * p * 2.03 + vec2(1.7, 9.2);
                a *= 0.5;
            }
            return v;
        }

        vec3 applyFocusAndVignette(vec3 col, vec2 uv, vec2 p) {
            vec2 aspect = vec2(uResolution.x / max(uResolution.y, 1.0), 1.0);
            float fd = length((uv - uFocusPos) * aspect);
            float glow = exp(-fd * fd * 4.5) * 0.24 * uIntensity;
            col += uFocusColor * glow;
            float vig = smoothstep(1.35, 0.28, length(p * vec2(0.82, 1.0)));
            col *= mix(0.62, 1.0, vig);
            if (uDark < 0.5) {
                col = mix(vec3(0.92, 0.94, 0.97), col, 0.48);
            }
            return clamp(col * (1.0 - uDim * 0.65), 0.0, 1.0);
        }
    """

    fun fragmentSourceFor(theme: ShaderTheme): String {
        val body = when (theme) {
            ShaderTheme.LIQUID_CAUSTICS -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float aspect = uResolution.x / max(uResolution.y, 1.0);
                    vec2 q = vec2(p.x * aspect, p.y) * 2.1;
                    float t = uTime * 0.55;
                    vec2 i = q;
                    float c = 0.0;
                    for (int n = 0; n < 4; n++) {
                        float fn = float(n + 1);
                        float tt = t * (0.8 + 0.14 * fn);
                        i = q + vec2(cos(tt - i.x) + sin(tt + i.y), sin(tt - i.y) + cos(tt + i.x));
                        float denom = max(length(vec2(q.x / max(abs(sin(i.x + tt)), 0.18), q.y / max(abs(cos(i.y + tt)), 0.18))), 0.25);
                        c += 1.0 / denom;
                    }
                    c = pow(clamp(c * 0.20, 0.0, 1.25), 2.1) * uIntensity;
                    vec3 deep = mix(vec3(0.015, 0.045, 0.095), uPrimary * 0.28, 0.5);
                    vec3 col = deep + mix(uPrimary, uSecondary, uv.y) * c * 0.85 + vec3(0.75, 0.92, 1.0) * c * 0.28;
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.AURORA_BOREALIS -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float t = uTime * 0.28;
                    vec3 sky = mix(vec3(0.015, 0.025, 0.055), vec3(0.04, 0.08, 0.16), uv.y * 0.7);
                    vec3 col = sky;
                    for (int i = 0; i < 3; i++) {
                        float fi = float(i);
                        float wave = sin(uv.x * (3.2 + fi * 1.4) + t * (1.1 + fi * 0.35) + fbm3(vec2(uv.x * 2.5 + t * 0.3, fi * 2.1)) * 2.2);
                        float centerY = 0.56 + fi * 0.08 + wave * 0.13;
                        float band = exp(-abs(uv.y - centerY) * (7.5 - fi * 1.2)) * smoothstep(0.10, 0.95, uv.y);
                        float ray = 0.6 + 0.4 * fbm3(vec2(uv.x * 12.0 + t * 0.5, uv.y * 2.0 - t * 0.2 + fi));
                        vec3 ribbonCol = mix(uPrimary, uSecondary, clamp(fi * 0.45 + (uv.y - 0.35), 0.0, 1.0));
                        col += ribbonCol * band * ray * (0.55 * uIntensity);
                    }
                    float starCell = hash21(floor(uv * vec2(120.0, 68.0)));
                    float twinkle = 0.65 + 0.35 * sin(uTime * 2.0 + starCell * 62.8);
                    float starMask = smoothstep(0.992, 1.0, starCell) * smoothstep(0.30, 0.90, uv.y) * twinkle;
                    col += vec3(0.85, 0.92, 1.0) * starMask * 0.75;
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.MOLTEN_SILK -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float aspect = uResolution.x / max(uResolution.y, 1.0);
                    vec2 q = vec2(p.x * aspect, p.y) * 1.6;
                    float t = uTime * 0.24;
                    vec2 w1 = vec2(fbm3(q + vec2(t, 0.0)), fbm3(q + vec2(5.2, 1.3 - t * 0.8)));
                    vec2 w2 = vec2(fbm3(q + 2.2 * w1 + vec2(1.7, 9.2 + t * 0.4)), fbm3(q + 2.0 * w1 + vec2(8.3, 2.8 - t * 0.3)));
                    float f = fbm3(q + 2.1 * w2);
                    vec3 base = vec3(0.025, 0.032, 0.062);
                    vec3 col = mix(base, uPrimary, smoothstep(0.18, 0.78, f) * 0.82);
                    col = mix(col, uSecondary, smoothstep(0.45, 0.95, w2.x) * 0.68);
                    float silkSheen = pow(smoothstep(0.55, 0.95, f), 2.5) * 0.38 * uIntensity;
                    col += vec3(0.85, 0.93, 1.0) * silkSheen;
                    gl_FragColor = vec4(applyFocusAndVignette(col * max(uIntensity, 0.5), uv, p), 1.0);
                }
            """
            ShaderTheme.RAIN_GLASS -> """
                float dropLayer(vec2 uv, float t, float scale) {
                    vec2 st = uv * vec2(scale * 1.8, scale);
                    st.y += t * 0.85;
                    vec2 id = floor(st);
                    vec2 gv = fract(st) - 0.5;
                    float rnd = hash21(id);
                    float wobble = sin(t * 2.1 + rnd * 6.283) * 0.14;
                    vec2 dp = gv - vec2((rnd - 0.5) * 0.5 + wobble, sin(t * 1.3 + rnd * 12.0) * 0.18);
                    dp.y *= 0.62;
                    float d = length(dp);
                    float head = smoothstep(0.14, 0.02, d);
                    float trail = smoothstep(0.055, 0.0, abs(dp.x)) * smoothstep(-0.48, 0.0, dp.y) * smoothstep(0.28, -0.05, dp.y);
                    return clamp(head + trail * 0.45, 0.0, 1.0);
                }
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float t = uTime * 0.35;
                    float d1 = dropLayer(uv, t, 7.0);
                    float d2 = dropLayer(uv + vec2(0.37, 0.19), t * 1.35, 12.0);
                    float drops = clamp(d1 + d2 * 0.7, 0.0, 1.0);
                    vec2 refractUv = uv + vec2(d1 - d2, d1 + d2) * 0.025;
                    vec3 bg = mix(vec3(0.02, 0.035, 0.07), vec3(0.05, 0.09, 0.16), 1.0 - refractUv.y);
                    for (int i = 0; i < 4; i++) {
                        float fi = float(i);
                        vec2 bp = vec2(fract(0.18 + fi * 0.23 + sin(t * 0.2 + fi) * 0.03), 0.25 + 0.14 * mod(fi * 1.7, 3.0));
                        float bd = length((refractUv - bp) * vec2(1.75, 1.0));
                        vec3 bCol = (mod(fi, 2.0) < 0.5) ? uPrimary : uSecondary;
                        bg += bCol * smoothstep(0.34, 0.04, bd) * 0.42 * uIntensity;
                    }
                    vec3 col = bg + vec3(0.75, 0.88, 1.0) * drops * 0.22 * uIntensity;
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.COSMIC_NEBULA -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float aspect = uResolution.x / max(uResolution.y, 1.0);
                    vec2 q = vec2(p.x * aspect, p.y);
                    float t = uTime * 0.16;
                    float n1 = fbm3(q * 1.65 + vec2(t, -t * 0.45));
                    float n2 = fbm3(q * 2.4 - vec2(t * 0.5, t * 0.7) + n1 * 0.9);
                    vec3 col = vec3(0.012, 0.012, 0.038);
                    col += uPrimary * pow(smoothstep(0.28, 0.92, n1), 1.8) * 0.72 * uIntensity;
                    col += uSecondary * pow(smoothstep(0.34, 0.95, n2), 2.1) * 0.65 * uIntensity;
                    float core = exp(-length(q * vec2(0.7, 1.25)) * 2.1);
                    col += mix(uPrimary, vec3(1.0), 0.35) * core * 0.22 * uIntensity;
                    vec2 starUv = uv + vec2(t * 0.04, t * 0.01);
                    float s1 = smoothstep(0.990, 1.0, hash21(floor(starUv * vec2(105.0, 60.0))));
                    float s2 = smoothstep(0.994, 1.0, hash21(floor((uv - vec2(t * 0.02, 0.0)) * vec2(160.0, 92.0))));
                    col += vec3(0.90, 0.94, 1.0) * (s1 * 0.8 + s2 * 0.55);
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.IRIDESCENT_FILM -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float aspect = uResolution.x / max(uResolution.y, 1.0);
                    vec2 q = vec2(p.x * aspect, p.y);
                    float t = uTime * 0.30;
                    float n = fbm3(q * 1.45 + vec2(t * 0.6, -t * 0.4));
                    float phase = n * 4.5 + length(q) * 1.3 - t * 0.8;
                    vec3 rainbow = 0.5 + 0.5 * cos(6.28318 * (phase + vec3(0.0, 0.33, 0.67)));
                    vec3 tint = mix(rainbow, mix(uPrimary, uSecondary, n), 0.38);
                    float ridge = smoothstep(0.35, 0.88, abs(sin(phase * 1.5)));
                    vec3 col = vec3(0.02, 0.024, 0.036) + tint * (0.28 + 0.42 * ridge) * uIntensity;
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.SUNSET_OCEAN -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float horizon = 0.46;
                    float t = uTime * 0.48;
                    vec3 col;
                    if (uv.y >= horizon) {
                        float skyT = (uv.y - horizon) / (1.0 - horizon);
                        col = mix(uPrimary, vec3(0.04, 0.05, 0.16), pow(skyT, 0.72));
                        float sunDist = length((uv - vec2(0.5, horizon + 0.06)) * vec2(1.75, 1.0));
                        col += mix(uSecondary, vec3(1.0, 0.92, 0.72), 0.65) * exp(-sunDist * sunDist * 14.0) * 0.75 * uIntensity;
                        float cloud = fbm3(vec2(uv.x * 3.0 + t * 0.08, skyT * 4.2));
                        col = mix(col, mix(uPrimary, vec3(1.0, 0.72, 0.48), 0.35), smoothstep(0.52, 0.85, cloud) * (1.0 - skyT) * 0.42);
                    } else {
                        float depth = max(horizon - uv.y, 0.02);
                        float rip = sin(uv.y * 95.0 / depth * 0.09 + t * 2.4 + fbm3(vec2(uv.x * 8.0, depth * 14.0 - t)) * 4.0);
                        vec3 water = mix(uSecondary * 0.32, vec3(0.02, 0.03, 0.09), clamp(depth * 1.9, 0.0, 1.0));
                        float sunPath = exp(-abs(uv.x - 0.5 + rip * 0.022) * (16.0 - depth * 12.0));
                        float glint = smoothstep(-0.2, 0.9, rip) * sunPath;
                        col = water + mix(uPrimary, vec3(1.0, 0.86, 0.55), 0.5) * glint * 0.85 * uIntensity;
                    }
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.HEARTH_EMBERS -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    float t = uTime * 0.55;
                    float n = fbm3(vec2(uv.x * 3.2, uv.y * 2.4 - t * 0.9));
                    float fireGlow = exp(-uv.y * 2.1) * (0.65 + 0.55 * n);
                    vec3 col = mix(vec3(0.035, 0.015, 0.012), uPrimary, fireGlow * 0.85 * uIntensity);
                    col += uSecondary * exp(-uv.y * 3.6) * n * 0.72 * uIntensity;
                    for (int i = 0; i < 4; i++) {
                        float fi = float(i);
                        float sx = fract(0.14 + fi * 0.21 + sin(t * 0.7 + fi * 3.1) * 0.06);
                        float sy = fract(t * (0.14 + fi * 0.04) + fi * 0.37);
                        float d = length((uv - vec2(sx, sy)) * vec2(1.75, 1.0));
                        float fade = (1.0 - sy) * smoothstep(0.0, 0.08, sy);
                        col += vec3(1.0, 0.76, 0.30) * exp(-d * d * 900.0) * fade * 1.15 * uIntensity;
                    }
                    gl_FragColor = vec4(applyFocusAndVignette(col, uv, p), 1.0);
                }
            """
            ShaderTheme.OFF -> """
                void main() {
                    vec2 uv = gl_FragCoord.xy / max(uResolution, vec2(1.0));
                    vec2 p = uv * 2.0 - 1.0;
                    gl_FragColor = vec4(applyFocusAndVignette(uPrimary * 0.08, uv, p), 1.0);
                }
            """
        }
        return HEADER + body
    }
}
