#!/usr/bin/env python3


import math
import os
import struct
import zlib

import numpy as np


def read_png_rgba(path: str) -> np.ndarray:
    """Minimal self-contained PNG reader returning uint8 RGBA (H, W, 4)."""
    with open(path, "rb") as f:
        data = f.read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", f"Invalid PNG header: {path}"
    pos = 8
    width = height = bit_depth = color_type = 0
    palette = None
    trns = None
    idat_chunks = []
    while pos < len(data):
        length = struct.unpack(">I", data[pos : pos + 4])[0]
        chunk_type = data[pos + 4 : pos + 8]
        chunk_data = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if chunk_type == b"IHDR":
            width, height, bit_depth, color_type, _, _, _ = struct.unpack(">IIBBBBB", chunk_data)
        elif chunk_type == b"PLTE":
            palette = np.frombuffer(chunk_data, dtype=np.uint8).reshape(-1, 3)
        elif chunk_type == b"tRNS":
            trns = np.frombuffer(chunk_data, dtype=np.uint8)
        elif chunk_type == b"IDAT":
            idat_chunks.append(chunk_data)
        elif chunk_type == b"IEND":
            break

    raw = zlib.decompress(b"".join(idat_chunks))
    if color_type == 6:
        bpp = 4
    elif color_type == 2:
        bpp = 3
    elif color_type == 3:
        bpp = 1
    elif color_type == 4:
        bpp = 2
    else:
        bpp = 1

    stride = width * bpp
    recon = np.zeros((height, stride), dtype=np.uint8)
    idx = 0
    for y in range(height):
        ftype = raw[idx]
        idx += 1
        row = np.frombuffer(raw[idx : idx + stride], dtype=np.uint8).copy()
        idx += stride
        if ftype == 1:
            for x in range(bpp, stride):
                row[x] = (int(row[x]) + int(row[x - bpp])) & 0xFF
        elif ftype == 2:
            if y > 0:
                row = ((row.astype(np.int32) + recon[y - 1].astype(np.int32)) & 0xFF).astype(np.uint8)
        elif ftype == 3:
            for x in range(stride):
                a = int(row[x - bpp]) if x >= bpp else 0
                b = int(recon[y - 1, x]) if y > 0 else 0
                row[x] = (int(row[x]) + ((a + b) >> 1)) & 0xFF
        elif ftype == 4:
            for x in range(stride):
                a = int(row[x - bpp]) if x >= bpp else 0
                b = int(recon[y - 1, x]) if y > 0 else 0
                c = int(recon[y - 1, x - bpp]) if (x >= bpp and y > 0) else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[x] = (int(row[x]) + pr) & 0xFF
        recon[y] = row

    out = np.zeros((height, width, 4), dtype=np.uint8)
    if color_type == 6:
        out[:] = recon.reshape((height, width, 4))
    elif color_type == 2:
        out[:, :, :3] = recon.reshape((height, width, 3))
        out[:, :, 3] = 255
    elif color_type == 3 and palette is not None:
        indices = recon.reshape((height, width))
        out[:, :, :3] = palette[indices]
        if trns is not None:
            alpha_lut = np.full(256, 255, dtype=np.uint8)
            alpha_lut[: len(trns)] = trns
            out[:, :, 3] = alpha_lut[indices]
        else:
            out[:, :, 3] = 255
    elif color_type == 4:
        ga = recon.reshape((height, width, 2))
        out[:, :, 0] = ga[:, :, 0]
        out[:, :, 1] = ga[:, :, 0]
        out[:, :, 2] = ga[:, :, 0]
        out[:, :, 3] = ga[:, :, 1]
    else:
        g = recon.reshape((height, width))
        out[:, :, 0] = g
        out[:, :, 1] = g
        out[:, :, 2] = g
        out[:, :, 3] = 255
    return out


def write_png_rgba(path: str, img: np.ndarray) -> None:
    """Writes uint8 RGBA (H, W, 4) array as a compressed PNG."""
    h, w, c = img.shape
    assert c == 4
    raw_rows = []
    for y in range(h):
        raw_rows.append(b"\x00" + img[y].tobytes())
    raw_data = b"".join(raw_rows)
    compressed = zlib.compress(raw_data, level=9)

    def chunk(ctype: bytes, cdata: bytes) -> bytes:
        crc = zlib.crc32(ctype + cdata) & 0xFFFFFFFF
        return struct.pack(">I", len(cdata)) + ctype + cdata + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", compressed) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)


def hash2d(ix: np.ndarray, iy: np.ndarray, seed: int) -> np.ndarray:
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0x7FFFFFFF
    n = (n ^ (n >> 13)) * 1274126177
    n = (n ^ (n >> 16)) & 0x7FFFFFFF
    return n.astype(np.float32) / float(0x7FFFFFFF)


def tileable_value_noise(x: np.ndarray, y: np.ndarray, period: int, seed: int) -> np.ndarray:
    """Smooth bicubic/quintic value noise tileable over `period`."""
    px = x * period
    py = y * period
    ix0 = np.floor(px).astype(np.int64)
    iy0 = np.floor(py).astype(np.int64)
    fx = px - ix0
    fy = py - iy0
    ix1 = (ix0 + 1) % period
    iy1 = (iy0 + 1) % period
    ix0 = ix0 % period
    iy0 = iy0 % period

    ux = fx * fx * fx * (fx * (fx * 6.0 - 15.0) + 10.0)
    uy = fy * fy * fy * (fy * (fy * 6.0 - 15.0) + 10.0)

    v00 = hash2d(ix0, iy0, seed)
    v10 = hash2d(ix1, iy0, seed)
    v01 = hash2d(ix0, iy1, seed)
    v11 = hash2d(ix1, iy1, seed)

    a = v00 + ux * (v10 - v00)
    b = v01 + ux * (v11 - v01)
    return a + uy * (b - a)


def tileable_fbm(x: np.ndarray, y: np.ndarray, base_period: int, octaves: int, seed: int) -> np.ndarray:
    val = np.zeros_like(x, dtype=np.float32)
    amp = 0.5
    norm = 0.0
    for i in range(octaves):
        p = base_period * (1 << i)
        val += amp * tileable_value_noise(x, y, p, seed + i * 31)
        norm += amp
        amp *= 0.5
    return val / norm


def tileable_billow_fbm(x: np.ndarray, y: np.ndarray, base_period: int, octaves: int, seed: int) -> np.ndarray:
    """Billow / cauliflower ridge noise (1 - |2n - 1|) for fluffy steam lobes."""
    val = np.zeros_like(x, dtype=np.float32)
    amp = 0.52
    norm = 0.0
    for i in range(octaves):
        p = base_period * (1 << i)
        n = tileable_value_noise(x, y, p, seed + i * 47)
        billow = 1.0 - np.abs(2.0 * n - 1.0)
        billow = np.power(np.clip(billow, 0.0, 1.0), 1.35)
        val += amp * billow
        norm += amp
        amp *= 0.52
    return val / norm


def curl_warp(x: np.ndarray, y: np.ndarray, base_period: int, strength: float, seed: int):
    """Computes divergence-free 2D curl warp (wx, wy) from a stream function psi."""
    eps = 1.0 / 128.0
    psi_xp = tileable_fbm(x + eps, y, base_period, 4, seed)
    psi_xm = tileable_fbm(x - eps, y, base_period, 4, seed)
    psi_yp = tileable_fbm(x, y + eps, base_period, 4, seed)
    psi_ym = tileable_fbm(x, y - eps, base_period, 4, seed)
    dpsi_dx = (psi_xp - psi_xm) / (2.0 * eps)
    dpsi_dy = (psi_yp - psi_ym) / (2.0 * eps)
    wx = (x + dpsi_dy * strength) % 1.0
    wy = (y - dpsi_dx * strength) % 1.0
    return wx, wy


def upscale_nearest_with_gutter(tile16: np.ndarray, scale: int = 5, gutter: int = 8) -> np.ndarray:
    """Upscales a 16x16 RGBA tile by `scale` (80x80) and pads with `gutter` (96x96)."""
    up = np.repeat(np.repeat(tile16[:16, :16], scale, axis=0), scale, axis=1)
    out = np.pad(up, ((gutter, gutter), (gutter, gutter), (0, 0)), mode="edge")
    return out


def build_burst_atlas(repo_root: str, flipbook_img: np.ndarray) -> np.ndarray:
    size = 1024
    atlas = np.zeros((size, size, 4), dtype=np.uint8)


    block_dir = os.path.join(repo_root, "src/main/resources/assets/sta/textures/block")
    tank_side = read_png_rgba(os.path.join(block_dir, "reinforced_fluid_tank.png"))[:16, :16]
    tank_top = read_png_rgba(os.path.join(block_dir, "reinforced_fluid_tank_top.png"))[:16, :16]
    tank_inner = read_png_rgba(os.path.join(block_dir, "reinforced_fluid_tank_inner.png"))[:16, :16]
    steel_casing = read_png_rgba(os.path.join(block_dir, "steel_casing.png"))[:16, :16]

    atlas[0:128, 0:128] = upscale_nearest_with_gutter(tank_side, 6, 16)
    atlas[0:128, 128:256] = upscale_nearest_with_gutter(tank_top, 6, 16)
    atlas[128:256, 0:128] = upscale_nearest_with_gutter(tank_inner, 6, 16)
    atlas[128:256, 128:256] = upscale_nearest_with_gutter(steel_casing, 6, 16)


    atlas[0:256, 256:512] = 255


    ny_grid, nx_grid = np.mgrid[0:256, 0:512].astype(np.float32)
    nx_norm = nx_grid / 512.0
    ny_norm = ny_grid / 256.0
    wx, wy = curl_warp(nx_norm, ny_norm, base_period=4, strength=0.085, seed=101)
    wx2, wy2 = curl_warp(wx, wy, base_period=8, strength=0.04, seed=202)
    fbm_val = tileable_fbm(wx2, wy2, base_period=4, octaves=6, seed=303)
    billow_val = tileable_billow_fbm(wx2, wy2, base_period=4, octaves=5, seed=404)
    cloud_density = np.power(np.clip(0.55 * billow_val + 0.45 * fbm_val, 0.0, 1.0), 0.9)
    cloud_lum = np.clip(0.86 + 0.14 * tileable_fbm((wx2 + 0.03) % 1.0, (wy2 - 0.03) % 1.0, 4, 4, 505), 0.0, 1.0)
    atlas[256:512, 0:512, 0] = (cloud_lum * 255).astype(np.uint8)
    atlas[256:512, 0:512, 1] = (cloud_lum * 255).astype(np.uint8)
    atlas[256:512, 0:512, 2] = (cloud_lum * 255).astype(np.uint8)
    atlas[256:512, 0:512, 3] = (cloud_density * 255).astype(np.uint8)


    gy, gx = np.mgrid[0:512, 0:512].astype(np.float32)
    nx = (gx - 255.5) / 255.5
    ny = (gy - 255.5) / 255.5
    r = np.sqrt(nx * nx + ny * ny)
    theta = np.arctan2(ny, nx)
    core = np.exp(-r * r * 5.2)
    halo = np.exp(-r * 2.6) * 0.65
    rays = (np.power(0.5 + 0.5 * np.cos(theta * 6.0), 8.0) * 0.14
            + np.power(0.5 + 0.5 * np.cos(theta * 4.0 + 0.4), 12.0) * 0.10) * np.exp(-r * 2.2) * np.clip(r * 3.0, 0.0, 1.0)
    edge_fade = np.clip((1.0 - r) / 0.15, 0.0, 1.0)
    glow_a = np.clip((core + halo + rays) * edge_fade, 0.0, 1.0)
    glow_rgb = np.clip(0.92 + 0.08 * core, 0.0, 1.0)
    atlas[0:512, 512:1024, 0] = (glow_rgb * 255).astype(np.uint8)
    atlas[0:512, 512:1024, 1] = (glow_rgb * 255).astype(np.uint8)
    atlas[0:512, 512:1024, 2] = (glow_rgb * 255).astype(np.uint8)
    atlas[0:512, 512:1024, 3] = (glow_a * 255).astype(np.uint8)


    atlas[512:1024, 0:512] = flipbook_img


    sy, sx = np.mgrid[0:512, 0:512].astype(np.float32)
    su = (sx - 255.5) / 255.5
    sv = (sy - 255.5) / 255.5
    along_env = np.exp(-su * su * 2.8) * np.clip(1.0 - np.abs(su), 0.0, 1.0)
    across_env = np.exp(-sv * sv * 18.0) * np.clip(1.0 - np.abs(sv), 0.0, 1.0)
    streak_noise = tileable_fbm(sx / 512.0, sy / 512.0, base_period=6, octaves=4, seed=707)
    streak_a = np.clip(along_env * across_env * (0.7 + 0.6 * streak_noise), 0.0, 1.0)
    atlas[512:1024, 512:1024, 0] = 255
    atlas[512:1024, 512:1024, 1] = 255
    atlas[512:1024, 512:1024, 2] = 255
    atlas[512:1024, 512:1024, 3] = (streak_a * 255).astype(np.uint8)

    return atlas


def build_steam_flipbook() -> np.ndarray:
    """Generates a 512x512 4x4 flipbook of 16 volumetric steam puff frames (128x128 each)."""
    size = 512
    cell = 128
    flipbook = np.zeros((size, size, 4), dtype=np.uint8)

    gy, gx = np.mgrid[0:cell, 0:cell].astype(np.float32)
    u = gx / float(cell)
    v = gy / float(cell)
    nx = (gx - 63.5) / 63.5
    ny = (gy - 63.5) / 63.5
    r = np.sqrt(nx * nx + ny * ny)
    theta = np.arctan2(ny, nx)

    for row in range(4):
        for col in range(4):
            frame_idx = row * 4 + col
            seed = 1000 + frame_idx * 97


            wx, wy = curl_warp(u, v, base_period=3, strength=0.09 + 0.02 * row, seed=seed)
            wx, wy = curl_warp(wx, wy, base_period=6, strength=0.045, seed=seed + 13)

            billow = tileable_billow_fbm(wx, wy, base_period=3, octaves=5, seed=seed + 29)
            fbm = tileable_fbm(wx, wy, base_period=4, octaves=5, seed=seed + 53)


            lobe_angle = theta + (frame_idx * 0.7)
            lobes = (0.12 * np.sin(lobe_angle * 3.0 + fbm * 2.5)
                     + 0.08 * np.cos(lobe_angle * 5.0 - billow * 3.0)
                     + 0.05 * np.sin(lobe_angle * 7.0 + seed))
            eff_r = r + lobes * np.clip(r * 1.4, 0.0, 1.0)

            if row == 0:

                radial_mask = np.clip(1.0 - np.power(np.clip(eff_r / 0.92, 0.0, 1.5), 2.2), 0.0, 1.0)
                density = radial_mask * np.clip(0.45 + 0.75 * billow + 0.25 * fbm, 0.0, 1.0)
                density = np.power(np.clip(density, 0.0, 1.0), 0.85)
            elif row == 1:

                swirl = r * 3.2 * (1.0 if (col % 2 == 0) else -1.0)
                sx = 0.5 + 0.45 * r * np.cos(theta + swirl)
                sy = 0.5 + 0.45 * r * np.sin(theta + swirl)
                vortex_n = tileable_billow_fbm(sx % 1.0, sy % 1.0, base_period=3, octaves=5, seed=seed + 71)
                radial_mask = np.clip(1.0 - np.power(np.clip(eff_r / 0.94, 0.0, 1.5), 2.0), 0.0, 1.0)
                crescent = 0.75 + 0.25 * np.sin(theta + swirl * 0.7)
                density = radial_mask * crescent * np.clip(0.35 + 0.85 * vortex_n, 0.0, 1.0)
            elif row == 2:

                fine_fbm = tileable_fbm(wx, wy, base_period=6, octaves=5, seed=seed + 83)
                radial_mask = np.clip(1.0 - np.power(np.clip(eff_r / 0.95, 0.0, 1.5), 1.7), 0.0, 1.0)
                wisps = np.clip((0.55 * fine_fbm + 0.45 * billow - 0.22) / 0.78, 0.0, 1.0)
                density = radial_mask * np.power(wisps, 1.25)
            else:

                radial_mask = np.clip(1.0 - np.power(np.clip(eff_r / 0.95, 0.0, 1.5), 1.8), 0.0, 1.0)
                ring_mod = 0.78 + 0.22 * np.sin(np.clip(r, 0.0, 1.0) * math.pi * 1.5)
                density = radial_mask * ring_mod * np.clip(0.35 + 0.65 * fbm + 0.25 * billow, 0.0, 1.0)


            border_fade = np.clip((0.97 - r) / 0.12, 0.0, 1.0)
            density = np.clip(density * border_fade, 0.0, 1.0)


            dome_z = np.sqrt(np.clip(1.0 - r * r, 0.0, 1.0))
            top_bias = 0.5 + 0.5 * (-ny * 0.55 + dome_z * 0.75)
            crevice = 0.85 + 0.15 * billow
            lum = np.clip((0.83 + 0.17 * top_bias) * crevice, 0.80, 1.0)

            y0, y1 = row * cell, (row + 1) * cell
            x0, x1 = col * cell, (col + 1) * cell
            flipbook[y0:y1, x0:x1, 0] = (lum * 255).astype(np.uint8)
            flipbook[y0:y1, x0:x1, 1] = (lum * 255).astype(np.uint8)
            flipbook[y0:y1, x0:x1, 2] = (lum * 255).astype(np.uint8)
            flipbook[y0:y1, x0:x1, 3] = (density * 255).astype(np.uint8)

    return flipbook


def main() -> None:
    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    misc_dir = os.path.join(repo_root, "src/main/resources/assets/sta/textures/misc")

    burst_path = os.path.join(misc_dir, "burst.png")
    flipbook_path = os.path.join(misc_dir, "steam_flipbook.png")
    flipbook_mcmeta = os.path.join(misc_dir, "steam_flipbook.png.mcmeta")

    flipbook_img = build_steam_flipbook()
    write_png_rgba(flipbook_path, flipbook_img)

    burst_img = build_burst_atlas(repo_root, flipbook_img)
    write_png_rgba(burst_path, burst_img)

    with open(flipbook_mcmeta, "w", encoding="utf-8") as f:
        f.write('{\n  "texture": {\n    "blur": true,\n    "clamp": true\n  }\n}\n')

    burst_kb = os.path.getsize(burst_path) / 1024.0
    flip_kb = os.path.getsize(flipbook_path) / 1024.0
    print(f"Generated {burst_path} ({burst_kb:.1f} KB)")
    print(f"Generated {flipbook_path} ({flip_kb:.1f} KB)")


if __name__ == "__main__":
    main()
