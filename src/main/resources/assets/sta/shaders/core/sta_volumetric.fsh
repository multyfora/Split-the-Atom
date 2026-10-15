#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec2 ScreenSize;
uniform float GameTime;

in float vertexDistance;
in vec2 texCoord0;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 vLocalUV;
flat in int vMode;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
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
    v += 0.500 * valueNoise(p);
    p = p * 2.03 + vec2(1.7, 9.2);
    v += 0.250 * valueNoise(p);
    p = p * 2.02 + vec2(8.3, 2.8);
    v += 0.125 * valueNoise(p);
    return v / 0.875;
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    vec4 color = tex * vertexColor * lightMapColor * ColorModulator;

    float tFlow = GameTime * 1200.0;

    if (vMode == 0) {

        vec2 noiseCoord = texCoord0 * 24.0 + vec2(tFlow * 0.12, -tFlow * 0.09);
        float micro = fbm3(noiseCoord);
        float billow = 1.0 - abs(2.0 * micro - 1.0);

        float r2 = dot(vLocalUV, vLocalUV);
        float domeZ = sqrt(max(0.0, 1.0 - r2));


        float edgeWeight = clamp(r2, 0.0, 1.0);
        float erodedAlpha = color.a * mix(1.0, smoothstep(0.12, 0.88, micro * 0.65 + tex.a * 0.55), edgeWeight * 0.65);


        float thinRim = 4.0 * erodedAlpha * (1.0 - min(0.92, erodedAlpha));
        float domeShade = 0.88 + 0.16 * (domeZ * 0.65 - vLocalUV.y * 0.35 + (billow - 0.5) * 0.22);
        vec3 litRgb = color.rgb * domeShade + color.rgb * (thinRim * 0.16 * micro);

        color.rgb = clamp(litRgb, vec3(0.0), vec3(1.0));
        color.a = erodedAlpha;
    } else if (vMode == 2) {

        vec2 nCoord = texCoord0 * 18.0 + vec2(tFlow * 0.25, tFlow * 0.17);
        float n = fbm3(nCoord);
        color.a *= (0.72 + 0.45 * n);
        color.rgb = min(vec3(1.0), color.rgb * (0.95 + 0.12 * n));
    } else if (vMode == 3) {

        vec2 nCoord = vec2(texCoord0.x * 32.0 - tFlow * 0.85, texCoord0.y * 16.0);
        float shimmer = fbm3(nCoord);
        float shear = smoothstep(0.32, 0.85, shimmer);
        color.a *= (0.45 + 0.75 * shear);
        color.rgb = min(vec3(1.0), color.rgb + vec3(0.06, 0.09, 0.14) * shear);
    }


    if (ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUV = gl_FragCoord.xy / ScreenSize;
        float sceneDepth = texture(Sampler1, screenUV).r;
        if (sceneDepth > 0.0001 && sceneDepth < 0.9999 && vMode != 1) {
            float p32 = ProjMat[3][2];
            float p22 = ProjMat[2][2];
            float ndcScene = sceneDepth * 2.0 - 1.0;
            float ndcFrag = gl_FragCoord.z * 2.0 - 1.0;
            float denomScene = ndcScene + p22;
            float denomFrag = ndcFrag + p22;
            if (abs(denomScene) > 1.0e-5 && abs(denomFrag) > 1.0e-5) {
                float linearScene = abs(p32 / denomScene);
                float linearFrag = abs(p32 / denomFrag);
                float depthDiff = linearScene - linearFrag;
                float softRange = (vMode == 0) ? 0.55 : 0.30;
                float softFade = smoothstep(0.0, softRange, max(0.0, depthDiff));
                color.a *= softFade;
            }
        }
    }

    if (color.a < 0.002) {
        discard;
    }

    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
