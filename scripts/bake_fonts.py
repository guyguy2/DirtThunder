#!/usr/bin/env python3
"""
Bake crisp 2x-supersampled BMFont (.fnt + .png) atlases from local OFL variable TTF fonts
for Dirt Thunder's UI/UX type-scale POCs (zero native gdx-freetype .so libs required).

Usage:
  uv run --no-project --with pillow python3 scripts/bake_fonts.py
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

REPO_ROOT = Path(__file__).resolve().parent.parent
WORKSPACE_ROOT = REPO_ROOT.parent.parent
OUT_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "fonts"

SPACE_GROTESK = WORKSPACE_ROOT / "games/memory-lights/app/src/main/res/font/space_grotesk_variable.ttf"
INTER = WORKSPACE_ROOT / "android-hub/templates/ui-kit/fonts/inter_variable.ttf"
JETBRAINS_MONO = WORKSPACE_ROOT / "apps/MathXRay/shared/src/commonMain/composeResources/font/jetbrains_mono_variable.ttf"

# Printable ASCII 32..126 + middle dot U+00B7 for clean metadata separators
CHARS = [chr(c) for c in range(32, 127)] + ["\u00b7"]

# (out_name, ttf_path, baked_px_size, wght_axis, tracking_px, pad_px)
# Sizes are baked at 2x virtual density so rendering at scale 0.5 (or ~0.45-0.65) stays razor sharp
# on 1080p/1440p phones while keeping textures small and fast to load.
FONT_SPECS = [
    ("dt_display_lg", SPACE_GROTESK, 56, 700, 0, 5),
    ("dt_ui_md",      INTER,         36, 600, 0, 4),
    ("dt_mono_md",    JETBRAINS_MONO, 36, 700, 0, 4),
]


def load_variable_font(path: Path, size: int, weight: int) -> ImageFont.FreeTypeFont:
    font = ImageFont.truetype(str(path), size=size)
    try:
        axes = font.get_variation_axes()
        values = []
        for ax in axes:
            name = ax.get("name", b"")
            if isinstance(name, bytes):
                name = name.decode("utf-8", errors="ignore")
            if "weight" in name.lower() or "wght" in name.lower():
                lo = ax.get("minimum", weight)
                hi = ax.get("maximum", weight)
                values.append(max(lo, min(hi, weight)))
            else:
                values.append(ax.get("default", 0))
        if values:
            font.set_variation_by_axes(values)
    except Exception:
        pass
    return font


def bake_atlas(name: str, ttf_path: Path, px_size: int, weight: int, tracking: int, pad: int) -> None:
    font = load_variable_font(ttf_path, px_size, weight)
    ascent, descent = font.getmetrics()
    line_height = ascent + descent

    # Render each glyph into a tight temporary alpha crop
    glyphs = []
    for ch in CHARS:
        code = ord(ch)
        xadvance = int(round(font.getlength(ch))) + tracking
        if ch == " ":
            glyphs.append({
                "id": code,
                "ch": ch,
                "img": None,
                "w": 0,
                "h": 0,
                "xoffset": 0,
                "yoffset": 0,
                "xadvance": max(xadvance, px_size // 4),
            })
            continue

        bbox = font.getbbox(ch, anchor="ls")  # relative to left-baseline
        if bbox is None:
            glyphs.append({
                "id": code,
                "ch": ch,
                "img": None,
                "w": 0,
                "h": 0,
                "xoffset": 0,
                "yoffset": 0,
                "xadvance": xadvance,
            })
            continue

        left, top, right, bottom = bbox
        gw = max(1, right - left)
        gh = max(1, bottom - top)
        # Render with 2px AA safety margin around bbox, then trim empty borders strictly
        margin = 3
        canvas = Image.new("RGBA", (gw + margin * 2, gh + margin * 2), (255, 255, 255, 0))
        draw = ImageDraw.Draw(canvas)
        draw.text((margin - left, margin - top), ch, font=font, fill=(255, 255, 255, 255), anchor="ls")
        alpha = canvas.split()[3]
        tb = alpha.getbbox()
        if tb is None:
            glyphs.append({
                "id": code,
                "ch": ch,
                "img": None,
                "w": 0,
                "h": 0,
                "xoffset": 0,
                "yoffset": 0,
                "xadvance": xadvance,
            })
            continue

        crop = canvas.crop(tb)
        cw, ch_px = crop.size
        xoffset = left - margin + tb[0]
        # BMFont yoffset is distance down from top of line (ascent is baseline)
        yoffset = ascent + (top - margin + tb[1])
        glyphs.append({
            "id": code,
            "ch": ch,
            "img": crop,
            "w": cw,
            "h": ch_px,
            "xoffset": xoffset,
            "yoffset": yoffset,
            "xadvance": xadvance,
        })

    # Choose power-of-two atlas width & shelf-pack with generous transparent padding (zero bleed!)
    visible = [g for g in glyphs if g["img"] is not None]
    total_area = sum((g["w"] + pad * 2) * (g["h"] + pad * 2) for g in visible)
    atlas_w = 256
    while atlas_w * atlas_w < total_area * 1.35 and atlas_w < 2048:
        atlas_w *= 2

    def pack(width: int):
        x = pad
        y = pad
        row_h = 0
        positions = {}
        for g in sorted(visible, key=lambda item: -item["h"]):
            gw, gh = g["w"], g["h"]
            if x + gw + pad > width:
                x = pad
                y += row_h + pad
                row_h = 0
            positions[g["id"]] = (x, y)
            x += gw + pad
            row_h = max(row_h, gh)
        total_h = y + row_h + pad
        return positions, total_h

    positions, req_h = pack(atlas_w)
    atlas_h = 64
    while atlas_h < req_h:
        atlas_h *= 2
    if atlas_h > atlas_w * 2 and atlas_w < 2048:
        atlas_w *= 2
        positions, req_h = pack(atlas_w)
        atlas_h = 64
        while atlas_h < req_h:
            atlas_h *= 2

    atlas = Image.new("RGBA", (atlas_w, atlas_h), (255, 255, 255, 0))
    for g in visible:
        px, py = positions[g["id"]]
        atlas.paste(g["img"], (px, py))

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    png_path = OUT_DIR / f"{name}.png"
    fnt_path = OUT_DIR / f"{name}.fnt"
    atlas.save(png_path, format="PNG", optimize=True)

    lines = [
        f'info face="{name}" size={px_size} bold={1 if weight >= 600 else 0} italic=0 charset="" unicode=1 stretchH=100 smooth=1 aa=1 padding={pad},{pad},{pad},{pad} spacing={pad},{pad}',
        f'common lineHeight={line_height} base={ascent} scaleW={atlas_w} scaleH={atlas_h} pages=1 packed=0',
        f'page id=0 file="{name}.png"',
        f'chars count={len(glyphs)}',
    ]
    for g in sorted(glyphs, key=lambda item: item["id"]):
        if g["img"] is None:
            gx = gy = 0
        else:
            gx, gy = positions[g["id"]]
        lines.append(
            f'char id={g["id"]:<4d} x={gx:<5d} y={gy:<5d} width={g["w"]:<4d} height={g["h"]:<4d} '
            f'xoffset={g["xoffset"]:<4d} yoffset={g["yoffset"]:<4d} xadvance={g["xadvance"]:<4d} page=0 chnl=15'
        )
    fnt_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    kb = png_path.stat().st_size / 1024.0
    print(f"Baked {name}: {atlas_w}x{atlas_h} ({kb:.1f} KB, lineHeight={line_height}, base={ascent})")


def main() -> None:
    for path in (SPACE_GROTESK, INTER, JETBRAINS_MONO):
        if not path.exists():
            raise FileNotFoundError(f"Missing workspace OFL font: {path}")
    for spec in FONT_SPECS:
        bake_atlas(*spec)


if __name__ == "__main__":
    main()
