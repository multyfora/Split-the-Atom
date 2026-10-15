package net.multyfora.sta.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
final class BurstDraw {

    static final int FRAME_COUNT = 7;

    static final float WHITE_U = 0.375F;
    static final float WHITE_V = 0.125F;

    static final float NOISE_U0 = 0.02F;
    static final float NOISE_U1 = 0.48F;
    static final float NOISE_V0 = 0.26F;
    static final float NOISE_V1 = 0.49F;

    static final float GLOW_U0 = 0.52F;
    static final float GLOW_U1 = 0.98F;
    static final float GLOW_V0 = 0.02F;
    static final float GLOW_V1 = 0.48F;

    static final float STREAK_U0 = 0.52F;
    static final float STREAK_U1 = 0.98F;
    static final float STREAK_V0 = 0.52F;
    static final float STREAK_V1 = 0.98F;

    static final int MODE_PUFF = 0;
    static final int MODE_SOLID = 1;
    static final int MODE_SHOCK = 2;
    static final int MODE_THROAT = 3;

    private BurstDraw() {
    }

    static float frameV(float localV, int frame) {
        return (frame + localV) / FRAME_COUNT;
    }

    static void flipbookPuff(VertexConsumer buf,
            float cx, float cy, float cz,
            float camRightX, float camRightY, float camRightZ,
            float camUpX, float camUpY, float camUpZ,
            float size, float rollAngle, int frameIndex,
            float topR, float topG, float topB,
            float botR, float botG, float botB,
            float alpha, int packedLight) {
        if (alpha <= 0.003F || size <= 0.008F) {
            return;
        }
        int frame = frameIndex & 15;
        int col = frame & 3;
        int row = (frame >>> 2) & 3;

        float pad = 0.0015F;
        float u0 = col * 0.125F + pad;
        float u1 = (col + 1) * 0.125F - pad;
        float v0 = 0.5F + row * 0.125F + pad;
        float v1 = 0.5F + (row + 1) * 0.125F - pad;

        float cos = (float) Math.cos(rollAngle) * size;
        float sin = (float) Math.sin(rollAngle) * size;


        float rx = camRightX * cos - camUpX * sin;
        float ry = camRightY * cos - camUpY * sin;
        float rz = camRightZ * cos - camUpZ * sin;

        float ux = camRightX * sin + camUpX * cos;
        float uy = camRightY * sin + camUpY * cos;
        float uz = camRightZ * sin + camUpZ * cos;


        float x0 = cx - rx - ux, y0 = cy - ry - uy, z0 = cz - rz - uz;
        float x1 = cx + rx - ux, y1 = cy + ry - uy, z1 = cz + rz - uz;
        float x2 = cx + rx + ux, y2 = cy + ry + uy, z2 = cz + rz + uz;
        float x3 = cx - rx + ux, y3 = cy - ry + uy, z3 = cz - rz + uz;


        float invSize = 1.0F / Math.max(0.01F, size);
        float w0 = clamp01(0.5F + (y0 - cy) * invSize * 0.5F);
        float w1 = clamp01(0.5F + (y1 - cy) * invSize * 0.5F);
        float w2 = clamp01(0.5F + (y2 - cy) * invSize * 0.5F);
        float w3 = clamp01(0.5F + (y3 - cy) * invSize * 0.5F);

        float r0 = lerp(botR, topR, w0), g0 = lerp(botG, topG, w0), b0 = lerp(botB, topB, w0);
        float r1 = lerp(botR, topR, w1), g1 = lerp(botG, topG, w1), b1 = lerp(botB, topB, w1);
        float r2 = lerp(botR, topR, w2), g2 = lerp(botG, topG, w2), b2 = lerp(botB, topB, w2);
        float r3 = lerp(botR, topR, w3), g3 = lerp(botG, topG, w3), b3 = lerp(botB, topB, w3);

        int l0 = StaVolumetricLighting.packWithShaderTags(packedLight, 0, MODE_PUFF);
        int l1 = StaVolumetricLighting.packWithShaderTags(packedLight, 1, MODE_PUFF);
        int l2 = StaVolumetricLighting.packWithShaderTags(packedLight, 2, MODE_PUFF);
        int l3 = StaVolumetricLighting.packWithShaderTags(packedLight, 3, MODE_PUFF);


        vertUv(buf, x0, y0, z0, u0, v1, r0, g0, b0, alpha, l0);
        vertUv(buf, x1, y1, z1, u1, v1, r1, g1, b1, alpha, l1);
        vertUv(buf, x2, y2, z2, u1, v0, r2, g2, b2, alpha, l2);

        vertUv(buf, x0, y0, z0, u0, v1, r0, g0, b0, alpha, l0);
        vertUv(buf, x2, y2, z2, u1, v0, r2, g2, b2, alpha, l2);
        vertUv(buf, x3, y3, z3, u0, v0, r3, g3, b3, alpha, l3);
    }

    static void tri(VertexConsumer buf,
            float ax, float ay, float az,
            float bx, float by, float bz,
            float cx, float cy, float cz,
            float r, float g, float b,
            float a0, float a1, float a2,
            int l0, int l1, int l2) {
        int tl0 = StaVolumetricLighting.packWithShaderTags(l0, 0, MODE_SOLID);
        int tl1 = StaVolumetricLighting.packWithShaderTags(l1, 1, MODE_SOLID);
        int tl2 = StaVolumetricLighting.packWithShaderTags(l2, 2, MODE_SOLID);
        vert(buf, ax, ay, az, r, g, b, a0, tl0);
        vert(buf, bx, by, bz, r, g, b, a1, tl1);
        vert(buf, cx, cy, cz, r, g, b, a2, tl2);
    }

    static void softPuff(VertexConsumer buf,
            float cx, float cy, float cz,
            float rx, float ry, float rz,
            float ux, float uy, float uz,
            float size, float angle,
            float uc, float vc, float hu, float hv,
            int segments,
            float alpha, float r, float g, float b, int light) {
        if (alpha <= 0.004F || size <= 0.01F) {
            return;
        }
        float cosA = (float) Math.cos(angle);
        float sinA = (float) Math.sin(angle);
        float midAlpha = alpha * 0.55F;
        int taggedLight = StaVolumetricLighting.packWithShaderTags(light, 0, MODE_SHOCK);
        for (int i = 0; i < segments; i++) {
            float a0 = (float) (Math.PI * 2.0) * i / segments;
            float a1 = (float) (Math.PI * 2.0) * (i + 1) / segments;
            float ox0 = (float) Math.cos(a0);
            float oy0 = (float) Math.sin(a0);
            float ox1 = (float) Math.cos(a1);
            float oy1 = (float) Math.sin(a1);

            float u0 = uc + (ox0 * cosA - oy0 * sinA) * hu;
            float v0 = vc + (ox0 * sinA + oy0 * cosA) * hv;
            float u1 = uc + (ox1 * cosA - oy1 * sinA) * hu;
            float v1 = vc + (ox1 * sinA + oy1 * cosA) * hv;

            float m0x = cx + (rx * ox0 + ux * oy0) * size * 0.55F;
            float m0y = cy + (ry * ox0 + uy * oy0) * size * 0.55F;
            float m0z = cz + (rz * ox0 + uz * oy0) * size * 0.55F;
            float m1x = cx + (rx * ox1 + ux * oy1) * size * 0.55F;
            float m1y = cy + (ry * ox1 + uy * oy1) * size * 0.55F;
            float m1z = cz + (rz * ox1 + uz * oy1) * size * 0.55F;
            float o0x = cx + (rx * ox0 + ux * oy0) * size;
            float o0y = cy + (ry * ox0 + uy * oy0) * size;
            float o0z = cz + (rz * ox0 + uz * oy0) * size;
            float o1x = cx + (rx * ox1 + ux * oy1) * size;
            float o1y = cy + (ry * ox1 + uy * oy1) * size;
            float o1z = cz + (rz * ox1 + uz * oy1) * size;

            triUv(buf, cx, cy, cz, uc, vc, alpha, taggedLight,
                    m0x, m0y, m0z, u0, v0, midAlpha, taggedLight,
                    m1x, m1y, m1z, u1, v1, midAlpha, taggedLight, r, g, b);
            triUv(buf, cx, cy, cz, uc, vc, alpha, taggedLight,
                    m1x, m1y, m1z, u1, v1, midAlpha, taggedLight,
                    m0x, m0y, m0z, u0, v0, midAlpha, taggedLight, r, g, b);
            triUv(buf, m0x, m0y, m0z, u0, v0, midAlpha, taggedLight,
                    o0x, o0y, o0z, u0, v0, 0.0F, taggedLight,
                    o1x, o1y, o1z, u1, v1, 0.0F, taggedLight, r, g, b);
            triUv(buf, m0x, m0y, m0z, u0, v0, midAlpha, taggedLight,
                    o1x, o1y, o1z, u1, v1, 0.0F, taggedLight,
                    m1x, m1y, m1z, u1, v1, midAlpha, taggedLight, r, g, b);
            triUv(buf, m0x, m0y, m0z, u0, v0, midAlpha, taggedLight,
                    o1x, o1y, o1z, u1, v1, 0.0F, taggedLight,
                    o0x, o0y, o0z, u0, v0, 0.0F, taggedLight, r, g, b);
            triUv(buf, m0x, m0y, m0z, u0, v0, midAlpha, taggedLight,
                    m1x, m1y, m1z, u1, v1, midAlpha, taggedLight,
                    o1x, o1y, o1z, u1, v1, 0.0F, taggedLight, r, g, b);
        }
    }

    static void triUv(VertexConsumer buf,
            float ax, float ay, float az, float au, float av, float aA, int lA,
            float bx, float by, float bz, float bu, float bv, float aB, int lB,
            float cx, float cy, float cz, float cu, float cv, float aC, int lC,
            float r, float g, float b) {
        vertUv(buf, ax, ay, az, au, av, r, g, b, aA, lA);
        vertUv(buf, bx, by, bz, bu, bv, r, g, b, aB, lB);
        vertUv(buf, cx, cy, cz, cu, cv, r, g, b, aC, lC);
    }

    static void quad2(VertexConsumer buf,
            float ax, float ay, float az, float au, float av, float aA, int lA,
            float bx, float by, float bz, float bu, float bv, float aB, int lB,
            float cx, float cy, float cz, float cu, float cv, float aC, int lC,
            float dx, float dy, float dz, float du, float dv, float aD, int lD,
            float r, float g, float b, float backMul) {
        quad2Mode(buf,
                ax, ay, az, au, av, aA, lA,
                bx, by, bz, bu, bv, aB, lB,
                cx, cy, cz, cu, cv, aC, lC,
                dx, dy, dz, du, dv, aD, lD,
                r, g, b, backMul, MODE_SHOCK);
    }

    static void quad2Mode(VertexConsumer buf,
            float ax, float ay, float az, float au, float av, float aA, int lA,
            float bx, float by, float bz, float bu, float bv, float aB, int lB,
            float cx, float cy, float cz, float cu, float cv, float aC, int lC,
            float dx, float dy, float dz, float du, float dv, float aD, int lD,
            float r, float g, float b, float backMul, int shaderMode) {
        int tlA = StaVolumetricLighting.packWithShaderTags(lA, 0, shaderMode);
        int tlB = StaVolumetricLighting.packWithShaderTags(lB, 1, shaderMode);
        int tlC = StaVolumetricLighting.packWithShaderTags(lC, 2, shaderMode);
        int tlD = StaVolumetricLighting.packWithShaderTags(lD, 3, shaderMode);

        vertUv(buf, ax, ay, az, au, av, r, g, b, aA, tlA);
        vertUv(buf, bx, by, bz, bu, bv, r, g, b, aB, tlB);
        vertUv(buf, cx, cy, cz, cu, cv, r, g, b, aC, tlC);
        vertUv(buf, ax, ay, az, au, av, r, g, b, aA, tlA);
        vertUv(buf, cx, cy, cz, cu, cv, r, g, b, aC, tlC);
        vertUv(buf, dx, dy, dz, du, dv, r, g, b, aD, tlD);
        if (backMul > 0.001F) {
            vertUv(buf, cx, cy, cz, cu, cv, r, g, b, aC * backMul, tlC);
            vertUv(buf, bx, by, bz, bu, bv, r, g, b, aB * backMul, tlB);
            vertUv(buf, ax, ay, az, au, av, r, g, b, aA * backMul, tlA);
            vertUv(buf, dx, dy, dz, du, dv, r, g, b, aD * backMul, tlD);
            vertUv(buf, cx, cy, cz, cu, cv, r, g, b, aC * backMul, tlC);
            vertUv(buf, ax, ay, az, au, av, r, g, b, aA * backMul, tlA);
        }
    }

    static void vert(VertexConsumer buf,
            float x, float y, float z, float r, float g, float b, float a, int light) {
        vertUv(buf, x, y, z, WHITE_U, WHITE_V, r, g, b, a, light);
    }

    static void vertUv(VertexConsumer buf,
            float x, float y, float z, float u, float v, float r, float g, float b, float a, int light) {
        buf.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setLight(light);
    }

    static float clamp01(float v) {
        return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
    }

    static float pow(float base, float exp) {
        return (float) Math.pow(base, exp);
    }

    static float ease(float u, float k) {
        return 1.0F - pow(1.0F - clamp01(u), k);
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    static float frac(float v) {
        return v - (float) Math.floor(v);
    }
}
