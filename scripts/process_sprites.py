#!/usr/bin/env python3
"""
Dirt Thunder 16-bit Sprite & Backdrop Processor.
Performs #FF00FF BFS flood-fill alpha-cut, enclosed interior magenta cutouts,
2-pixel edge despill, backdrop brightness attenuation + vignette, and builds
a dark checkerboard QA contact sheet.

Run via:
  uv run --no-project --with pillow --with numpy python3 scripts/process_sprites.py <art_dir>
"""
import glob
import math
import os
import sys
from collections import deque

import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

REPO_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_DIR, "app", "src", "main", "assets", "sprites")

BACKDROPS = ["bg_night_stadium"]
SPRITES = {
    "truck_red": 64,
    "truck_steel": 64,
    "truck_blue": 64,
    "truck_amber": 64,
    "pickup_cash": 44,
    "pickup_nitro": 44,
    "prop_tire_stack": 40,
    "prop_flag_arch": 64,
    "icon_shop_speed": 48,
    "icon_shop_accel": 48,
    "icon_shop_tires": 48,
    "icon_shop_shocks": 48,
    "icon_shop_nitro": 48,
}


def find_latest(art_dir: str, name: str) -> str:
    matches = sorted(glob.glob(os.path.join(art_dir, f"{name}_*.jpg")))
    if not matches:
        matches = sorted(glob.glob(os.path.join(art_dir, f"{name}_*.png")))
    if not matches:
        raise FileNotFoundError(f"Missing generated image for {name} in {art_dir}")
    return matches[-1]


def process_backdrop(art_dir: str, name: str) -> Image.Image:
    img = Image.open(find_latest(art_dir, name)).convert("RGB")
    img = img.resize((1024, 576), Image.Resampling.LANCZOS)
    # Attenuate brightness (~0.72x) + edge vignette so dirt track and trucks pop
    img = ImageEnhance.Brightness(img).enhance(0.72)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.30 * (nx * nx * 0.55 + ny * ny * 0.45), 0.55, 1.0)[..., None]
    out = Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def process_sprite(art_dir: str, name: str, target_h: int) -> Image.Image:
    arr = np.array(Image.open(find_latest(art_dir, name)).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q = deque()

    # 1. Seed perimeter pixels and run 4-neighbor BFS flood-fill
    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))

    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    # 2. Interior pure-magenta pass for enclosed cutouts (rollbars, gantry trusses, gaps)
    r_ch = arr[:, :, 0].astype(np.int16)
    g_ch = arr[:, :, 1].astype(np.int16)
    b_ch = arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0)
        | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1)
        | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0

    # 3. 2-pixel edge despill to remove pink JPEG anti-aliasing halos
    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = (
            dilated
            | np.roll(dilated, -1, axis=0)
            | np.roll(dilated, 1, axis=0)
            | np.roll(dilated, -1, axis=1)
            | np.roll(dilated, 1, axis=1)
        )
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64

    # 4. Tight-crop with 2px pad and resize cleanly
    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def build_contact_sheet(backdrops: dict, sprites: dict, contact_path: str) -> None:
    os.makedirs(os.path.dirname(contact_path), exist_ok=True)
    cols = 5
    cell_w, cell_h = 180, 170
    rows = math.ceil(len(sprites) / cols)
    sheet_w = cols * cell_w + 20
    sheet_h = 260 + rows * cell_h + 20
    sheet = Image.new("RGB", (sheet_w, sheet_h), (11, 16, 32))
    draw = ImageDraw.Draw(sheet)

    # Backdrop thumbnail at top
    bx = 16
    for name, img in backdrops.items():
        thumb = img.resize((384, 216), Image.Resampling.LANCZOS)
        sheet.paste(thumb, (bx, 24))
        draw.text((bx, 6), f"{name} ({img.width}x{img.height})", fill=(248, 250, 252))
        bx += 400

    # Checkerboard tiles for every alpha-cut sprite (scaled 2x for crisp inspection)
    y0 = 260
    for idx, (name, img) in enumerate(sprites.items()):
        c = idx % cols
        r = idx // cols
        cx = 10 + c * cell_w
        cy = y0 + r * cell_h
        tile_w, tile_h = cell_w - 10, cell_h - 24
        for py in range(0, tile_h, 12):
            for px in range(0, tile_w, 12):
                col = (28, 20, 18) if ((px // 12 + py // 12) % 2 == 0) else (44, 32, 28)
                draw.rectangle([cx + px, cy + py, cx + min(tile_w, px + 12), cy + min(tile_h, py + 12)], fill=col)

        scale = min((tile_w - 16) / max(1, img.width), (tile_h - 16) / max(1, img.height), 2.5)
        dw = max(1, int(round(img.width * scale)))
        dh = max(1, int(round(img.height * scale)))
        preview = img.resize((dw, dh), Image.Resampling.NEAREST)
        ox = cx + (tile_w - dw) // 2
        oy = cy + (tile_h - dh) // 2
        sheet.paste(preview, (ox, oy), preview)
        draw.text((cx + 4, cy + tile_h + 3), f"{name} ({img.width}x{img.height})", fill=(226, 232, 240))

    sheet.save(contact_path, optimize=True)
    print(f"Wrote contact sheet: {contact_path}")


def main() -> None:
    if len(sys.argv) < 2:
        print("Usage: process_sprites.py <art_dir> [contact_sheet_path]")
        sys.exit(1)
    art_dir = sys.argv[1]
    contact_path = sys.argv[2] if len(sys.argv) > 2 else os.path.join(art_dir, "scratch", "sprite_contact_sheet.png")
    os.makedirs(OUT_DIR, exist_ok=True)

    processed_bg = {}
    for name in BACKDROPS:
        processed_bg[name] = process_backdrop(art_dir, name)
        print(f"Processed backdrop: {name}.png")

    processed_sprites = {}
    for name, target_h in SPRITES.items():
        img = process_sprite(art_dir, name, target_h)
        processed_sprites[name] = img
        print(f"Processed sprite: {name}.png -> {img.size}")

    build_contact_sheet(processed_bg, processed_sprites, contact_path)


if __name__ == "__main__":
    main()
