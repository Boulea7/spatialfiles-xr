#!/usr/bin/env python3
"""SpatialFiles (空间文件柜) store-material pipeline.

Produces the PICO Vibe Lab / Space Program marketing images from the JVM-rendered
real Compose screens and the bundled SIL-OFL Noto Sans SC font (no network, no
Node):

  store/poster-2560x1440.jpg        required wide poster, exact 2560x1440 JPG <= 5 MiB
  store/detail-1.jpg .. detail-4.jpg  four detail images, each 2560x1440 JPG <= 4 MiB
  store/square-poster-1024.jpg      Space Program square poster, 1024x1024 JPG <= 5 MiB

Each detail card carries a short user-facing title, one plain-language sentence
and a corner provenance badge: ``真实界面 · JVM 渲染`` when the card is built
from the JVM-rendered ``store/screens/real-*.png`` captures, or ``示意`` when it
falls back to the built-in schematic mock.

Brand badge, repository URL / footer line and frame caption are parameterized
(``--brand-badge`` / ``--repo-url`` / ``--footer`` / ``--frame-caption``) with
SpatialFiles defaults; the script never hardcodes the upstream VibeLab Starter
branding. Poster copy and feature chips describe the shipped v1.0 value in plain
user language (manage local / USB files in the headset, open GazeDrop files with
one tap, preview ZIP/PDF/images without switching apps, access only the folders
the user authorizes); SMB is planned for v1.1 and therefore absent from the
v1.0 artwork.

Default source selection (no flags): the script first looks for the real Compose
screens rendered by `./gradlew :app:recordStoreScreens` into
`store/screens/real-*.png` and composites `real-cabinet-zh.png` (W1 file cabinet)
into the wide poster. The four detail cards map to
`real-preview-image-zh.png` (image preview), `real-preview-pdf-zh.png` (PDF
preview), `real-preview-zip-zh.png` (ZIP tree / extract) and
`real-gazedrop-inbox-zh.png` (GazeDrop inbox; falls back to
`real-cabinet-zh.png`). When a screen is absent it falls back to the built-in
clean mock of the two-window UI so the pipeline still ships spec-valid
placeholder material, and prints/stamps the notice 「当前为示意界面」 plus the
「示意」 corner badge.

Pass a real headset screenshot with --screenshot (any size; it is always
scaled in full proportion into the aspect-matched glass frame with no edge
cropping) to override the poster/detail source for both images.

Badge/capsule white text is WCAG contrast-checked: the badge fill is
automatically darkened until the measured white-on-badge contrast is at least
4.5:1, and every measured ratio is printed in the pipeline log. Chinese copy
is wrapped with CJK-aware rules (ASCII words stay intact; breaks prefer
punctuation/spaces/interpunct and protected two-character words).

Requirements: Pillow. Install into a virtualenv (recommended on Homebrew/uv
Python, which is PEP 668 externally managed):
``python3 -m venv .venv && .venv/bin/pip install pillow`` then run with
``.venv/bin/python tools/make_poster.py``; or use uv:
``uv run --with pillow python3 tools/make_poster.py``.

Examples:
  uv run --with pillow python3 tools/make_poster.py
  python3 tools/make_poster.py --screenshot store/source/headset-capture.png \\
      --title "空间文件柜" --title-en "SpatialFiles" \\
      --brand-badge "SPATIALFILES · SPACE PROGRAM" \\
      --repo-url "https://github.com/Boulea7/spatialfiles-xr"
"""

from __future__ import annotations

import argparse
import io
import sys
from collections.abc import Callable
from pathlib import Path
from typing import NamedTuple

try:
    from PIL import Image, ImageDraw, ImageFilter, ImageFont
except ImportError:  # pragma: no cover
    sys.stderr.write(
        "ERROR: Pillow is required by tools/make_poster.py.\n"
        "Recommended (works on Homebrew/uv/PEP 668 Python):\n"
        "  python3 -m venv .venv && .venv/bin/pip install pillow\n"
        "  .venv/bin/python tools/make_poster.py\n"
        "Or with uv:  uv venv && uv pip install pillow && uv run python tools/make_poster.py\n"
        "On a non-externally-managed Python you may also use:  python3 -m pip install --user pillow\n"
    )
    raise SystemExit(2)

W, H = 2560, 1440
SQUARE = 1024
MAX_JPG_BYTES = 5 * 1024 * 1024
# The four store detail cards are held to the tighter 4 MiB delivery target.
DETAIL_MAX_JPG_BYTES = 4 * 1024 * 1024

# Corner provenance badges stamped on every detail card.
REAL_SCREEN_BADGE = "真实界面 · JVM 渲染"
SCHEMATIC_BADGE = "示意"

INK = (31, 36, 48)
INK_SECONDARY = (74, 81, 96)
INK_MUTED = (102, 112, 127)
ACCENT = (46, 91, 255)
ACCENT_DEEP = (31, 71, 214)
WHITE = (255, 255, 255)
BG_TOP = (255, 255, 255)
BG_BOTTOM = (233, 240, 255)
GLASS = (255, 255, 255)

# White text on badges/capsules must clear WCAG AA for normal text. Store QA
# repeatedly measured borderline brand pills at 3.9-4.2:1, so every
# white-on-color pill is run through contrast_safe_badge_fill() below.
MIN_BADGE_CONTRAST = 4.5

# --------------------------------------------------------------------------- #
# SpatialFiles branding defaults (overridable via CLI; never the starter's)
# --------------------------------------------------------------------------- #

DEFAULT_BRAND_BADGE = "SPATIALFILES · 空间文件柜"
DEFAULT_REPO_URL = "https://github.com/Boulea7/spatialfiles-xr"
DEFAULT_FOOTER = "github.com/Boulea7/spatialfiles-xr  ·  空间文件柜 SpatialFiles"
DEFAULT_FRAME_CAPTION = "空间文件柜主界面 · 真实 Compose 渲染"

# v1.0 shipped value points only, written as user-facing benefits (no
# implementation vocabulary such as SAF / dp hot zones / five-state transfers /
# opacity toggles). SMB is deferred to v1.1 (no INTERNET permission in v1.0),
# so no SMB/NAS chip may appear on the v1.0 store artwork.
DEFAULT_SUBTITLE = (
    "在头显里直接管理本机与 U 盘文件；GazeDrop 收到的文件一键打开；"
    "ZIP、PDF、图片不用切应用就能看；不申请「所有文件」权限，只访问你授权的文件夹。"
)

# Six short chips (the store set keeps 4-6): each is a plain-language value phrase.
DEFAULT_FEATURE_CHIPS: tuple[str, ...] = (
    "本机 / U 盘文件",
    "GazeDrop 一键打开",
    "ZIP / PDF / 图片",
    "不用切换应用",
    "只访问授权文件夹",
    "中英双语",
)

# Square poster carries the same value message in a compact one-line tagline
# plus the same chip set re-flowed into two centered rows.
DEFAULT_SQUARE_TAGLINE = "在头显里管理文件 · 收到的文件一键打开"


class DetailSpec(NamedTuple):
    """One store detail card: output file, preferred real-screen candidates,
    short title, English tag line and one plain-language sentence."""

    filename: str
    sources: tuple[str, ...]
    title_zh: str
    title_en: str
    description: str
    badge: str = REAL_SCREEN_BADGE


# Four 2560x1440 detail cards. detail-1 is the pre-existing image-preview card
# (its CLI --caption/--caption-en defaults are preserved); detail-2..4 cover
# PDF/image preview, ZIP browse+extract and the GazeDrop inbox. Every card is
# composited from a real JVM-rendered Compose screen and stamped
# REAL_SCREEN_BADGE; the pipeline swaps in the schematic mock + SCHEMATIC_BADGE
# only when a candidate PNG is missing.
DEFAULT_DETAIL_SPECS: tuple[DetailSpec, ...] = (
    DetailSpec(
        "detail-1.jpg",
        (
            "real-preview-image-zh.png",
            "real-transfers-zh.png",
            "real-preview-zip-zh.png",
            "real-cabinet-list-zh.png",
        ),
        "文件柜主窗 + 独立预览窗 · 传输状态实时可见",
        "Cabinet window + independent preview window with live transfers",
        "在头显里看图、看文件，传输进度随时可见。",
    ),
    DetailSpec(
        "detail-2.jpg",
        ("real-preview-pdf-zh.png", "real-preview-image-zh.png"),
        "PDF 文档，头显里直接看",
        "Read PDFs and images right in the headset",
        "翻页、缩放、旋转都在预览窗里完成；图片也一样，不用切换应用。",
    ),
    DetailSpec(
        "detail-3.jpg",
        ("real-preview-zip-zh.png",),
        "ZIP 浏览与解压",
        "Browse ZIP contents and extract in one tap",
        "目录一层层展开，单个文件可以先预览，也能一键全部解压。",
    ),
    DetailSpec(
        "detail-4.jpg",
        ("real-gazedrop-inbox-zh.png", "real-cabinet-zh.png"),
        "GazeDrop 收件箱直达",
        "GazeDrop inbox: open received files instantly",
        "别人投递给头显的文件自动进入收件箱，点开就能预览。",
    ),
)


def footer_from_repo_url(repo_url: str) -> str:
    """Build the small footer line from a repository URL (host/path only)."""
    host_path = repo_url.removeprefix("https://").removeprefix("http://").rstrip("/")
    return f"{host_path}  ·  空间文件柜 SpatialFiles"


# --------------------------------------------------------------------------- #
# WCAG contrast safety for badge / capsule text
# --------------------------------------------------------------------------- #

def srgb_channel_to_linear(value: int) -> float:
    """Convert one 0-255 sRGB channel to linear light (0.0..1.0)."""
    c = value / 255.0
    if c <= 0.04045:
        return c / 12.92
    return ((c + 0.055) / 1.055) ** 2.4


def relative_luminance(color: tuple[int, int, int] | tuple[int, int, int, int]) -> float:
    """WCAG 2.1 relative luminance of an sRGB color."""
    r, g, b = color[0], color[1], color[2]
    return (
        0.2126 * srgb_channel_to_linear(r)
        + 0.7152 * srgb_channel_to_linear(g)
        + 0.0722 * srgb_channel_to_linear(b)
    )


def contrast_ratio(
    fg: tuple[int, int, int] | tuple[int, int, int, int],
    bg: tuple[int, int, int] | tuple[int, int, int, int],
) -> float:
    """WCAG contrast ratio between two sRGB colors (range ~1..21)."""
    l_fg = relative_luminance(fg)
    l_bg = relative_luminance(bg)
    lighter, darker = max(l_fg, l_bg), min(l_fg, l_bg)
    return (lighter + 0.05) / (darker + 0.05)


def format_hex(color: tuple[int, ...]) -> str:
    return "#" + "".join(f"{int(c):02X}" for c in color[:3])


def darken_for_contrast(
    bg: tuple[int, int, int],
    fg: tuple[int, int, int] = WHITE,
    min_ratio: float = MIN_BADGE_CONTRAST,
    *,
    max_steps: int = 96,
    factor: float = 0.93,
) -> tuple[tuple[int, int, int], float]:
    """Darken ``bg`` toward black until ``fg`` contrasts at ``min_ratio``.

    Returns the adjusted opaque color and the measured ratio. White text on a
    light brand pill that only measures ~4.0:1 is pushed to a contrast-safe
    shade instead of shipping a borderline badge. Darkening is monotonic, so
    the loop always converges (black vs white is 21:1).
    """
    current = (int(bg[0]), int(bg[1]), int(bg[2]))
    ratio = contrast_ratio(fg, current)
    if ratio >= min_ratio:
        return current, ratio
    for _ in range(max_steps):
        current = (
            max(0, int(round(current[0] * factor))),
            max(0, int(round(current[1] * factor))),
            max(0, int(round(current[2] * factor))),
        )
        ratio = contrast_ratio(fg, current)
        if ratio >= min_ratio:
            return current, ratio
    return (0, 0, 0), contrast_ratio(fg, (0, 0, 0))


def contrast_safe_badge_fill(
    fill: tuple[int, int, int] | tuple[int, int, int, int],
    *,
    text_color: tuple[int, int, int] = WHITE,
    min_ratio: float = MIN_BADGE_CONTRAST,
    label: str = "badge",
    emit: bool = True,
) -> tuple[int, int, int, int]:
    """Return a badge fill guaranteed to contrast with ``text_color``.

    Measures the actual WCAG ratio, darkens the fill RGB when it is below
    ``min_ratio`` (preserving alpha), and prints the measured contrast so the
    pipeline log records the final number for every badge/capsule.
    """
    alpha = fill[3] if len(fill) == 4 else 255
    base = (int(fill[0]), int(fill[1]), int(fill[2]))
    before = contrast_ratio(text_color, base)
    safe_rgb, after = darken_for_contrast(base, text_color, min_ratio)
    if emit:
        if before >= min_ratio:
            print(
                f"[contrast] {label}: {format_hex(text_color)} text on "
                f"{format_hex(base)} = {before:.2f}:1 (>= {min_ratio:.1f}) OK"
            )
        else:
            print(
                f"[contrast] {label}: {format_hex(text_color)} on {format_hex(base)} "
                f"= {before:.2f}:1 (< {min_ratio:.1f}); darkened badge to "
                f"{format_hex(safe_rgb)} -> measured {after:.2f}:1"
            )
    return (safe_rgb[0], safe_rgb[1], safe_rgb[2], alpha)


# --------------------------------------------------------------------------- #
# Fonts and text
# --------------------------------------------------------------------------- #

def load_font(size: int, weight: int = 700, font_path: Path | None = None) -> ImageFont.FreeTypeFont:
    candidates = []
    if font_path is not None:
        candidates.append(font_path)
    root = Path(__file__).resolve().parent.parent
    candidates.append(root / "tools/fonts/NotoSansSC-VF.ttf")
    candidates.extend(
        [
            Path("/System/Library/Fonts/PingFang.ttc"),
            Path("/System/Library/Fonts/Hiragino Sans GB.ttc"),
            Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"),
            Path("/usr/share/fonts/truetype/noto/NotoSansSC-Regular.ttf"),
        ]
    )
    for path in candidates:
        try:
            font = ImageFont.truetype(str(path), size)
            try:
                font.set_variation_by_axes([weight])
            except Exception:
                try:
                    font.set_variation_by_name("Bold" if weight >= 600 else "Regular")
                except Exception:
                    pass
            return font
        except Exception:
            continue
    return ImageFont.load_default()


def text_width(draw: ImageDraw.ImageDraw, text: str, font: ImageFont.ImageFont) -> float:
    box = draw.textbbox((0, 0), text, font=font)
    return box[2] - box[0]


# Small lexicon of common Chinese two- (and three-) character store-copy words
# that must never be split across two lines. The list covers this template's
# own marketing copy plus the most frequent store-listing words; unknown Han
# runs still get the every-two-Han-character boundary preference in wrap_text.
CJK_UNBREAKABLE_WORDS: frozenset[str] = frozenset(
    """
    高频 自动 窗口 多窗 协同 状态 实时 同步 中英 双语 模板 空间 应用 质量
    主窗 第二 热区 图标 管线 按钮 计数 详情 检视 打开 右侧 体验 独立 分享
    基本 要求 点击 下方 手势 返回 生命 周期 提示 声音 招呼 问候 本次 每次
    对齐 特性 标签 发布 指南 字段 平台 渲染 截图 海报 商店 上架 提交 审核
    安装 启动 页面 交互 动画 透明 圆角 卡片 徽章 胶囊 对比 换行 断行 主窗口
    第二窗口 检视窗 提示音 计数详情
    """.split()
)

# CJK / full-width punctuation after which a line break is preferred, plus the
# Chinese interpunct 间隔号 (U+00B7 middle dot, U+30FB katakana middle dot,
# U+2022 bullet).
_CJK_PUNCT_CHARS = set("，。、；：？！“”‘’（）《》【】〈〉…—·・•～￥％")
_CJK_PUNCT_RANGES = ((0x3000, 0x303F), (0xFF00, 0xFFEF))


def is_han_char(ch: str) -> bool:
    """True for CJK Unified Ideographs (including Ext A and Ext B)."""
    o = ord(ch)
    return (
        0x4E00 <= o <= 0x9FFF
        or 0x3400 <= o <= 0x4DBF
        or 0x20000 <= o <= 0x2A6DF
        or 0x2A700 <= o <= 0x2B73F
    )


def is_cjk_punct_char(ch: str) -> bool:
    if ch in _CJK_PUNCT_CHARS:
        return True
    o = ord(ch)
    return any(lo <= o <= hi for lo, hi in _CJK_PUNCT_RANGES)


class _WrapToken(tuple):
    """Atomic wrapping token: ``(kind, text)`` with kind in
    ``nl | sp | word | han | punct``."""

    __slots__ = ()

    def __new__(cls, kind: str, text: str) -> "_WrapToken":
        return tuple.__new__(cls, (kind, text))

    @property
    def kind(self) -> str:
        return self[0]

    @property
    def text(self) -> str:
        return self[1]


def tokenize_cjk(
    text: str,
    unbreakable: frozenset[str] | set[str] = CJK_UNBREAKABLE_WORDS,
) -> list[_WrapToken]:
    """Split text into atomic wrapping units.

    * ASCII/Latin/digit runs (with attached ASCII punctuation such as
      ``Multi-window`` or ``ZH/EN``) stay one ``word`` token, so an ASCII
      word is never broken in the middle.
    * Han runs are greedily matched against ``unbreakable`` words (longest
      first); a matched word becomes one atomic ``han`` token and is never
      split.
    * Each CJK/full-width punctuation mark (and the interpunct) is its own
      ``punct`` token; the greedy wrapper breaks right after it.
    * Whitespace runs collapse to one ``sp`` token; ``\\n`` is a hard ``nl``.
    """
    words = sorted(unbreakable, key=len, reverse=True)
    tokens: list[_WrapToken] = []
    i = 0
    n = len(text)
    while i < n:
        ch = text[i]
        if ch == "\n":
            tokens.append(_WrapToken("nl", ch))
            i += 1
        elif ch.isspace():
            j = i + 1
            while j < n and text[j].isspace() and text[j] != "\n":
                j += 1
            tokens.append(_WrapToken("sp", text[i:j]))
            i = j
        elif is_han_char(ch):
            matched: str | None = None
            for word in words:
                if len(word) >= 2 and text.startswith(word, i):
                    matched = word
                    break
            if matched is not None:
                tokens.append(_WrapToken("han", matched))
                i += len(matched)
            else:
                tokens.append(_WrapToken("han", ch))
                i += 1
        elif is_cjk_punct_char(ch):
            tokens.append(_WrapToken("punct", ch))
            i += 1
        else:
            j = i + 1
            while j < n:
                cj = text[j]
                if cj.isspace() or cj == "\n" or is_han_char(cj) or is_cjk_punct_char(cj):
                    break
                j += 1
            tokens.append(_WrapToken("word", text[i:j]))
            i = j
    return tokens


def _render_tokens(tokens: list[_WrapToken], start: int, end: int) -> str:
    """Concatenate tokens for a line, collapsing whitespace to one space and
    stripping trailing spaces (matching the historical wrap_cjk output)."""
    out = ""
    for tok in tokens[start:end]:
        if tok.kind == "sp":
            if out and not out.endswith(" "):
                out += " "
        else:
            out += tok.text
    return out.rstrip()


def wrap_text(
    text: str,
    max_width: int | float,
    measure: Callable[[str], float],
    unbreakable: frozenset[str] | set[str] = CJK_UNBREAKABLE_WORDS,
) -> list[str]:
    """Greedy CJK-aware line wrapping with word protection.

    This is the Pillow-free core of :func:`wrap_cjk`; ``measure`` maps a
    candidate line string to its rendered width (tests pass a simple counting
    measurer). Rules:

    1. ASCII ``word`` tokens are atomic — never break inside a Latin word.
    2. The greedy scan breaks immediately after a fitting CJK punctuation mark,
       space or interpunct, so Chinese copy prefers those boundaries.
    3. Words in ``unbreakable`` are atomic; for ordinary runs of single Han
       characters the forced break is shifted to an even Han-character
       boundary when possible (the "break every two Han chars" preference),
       which keeps common two-character words together even without a lexicon
       entry.
    """
    tokens = tokenize_cjk(text, unbreakable)
    lines: list[str] = []
    start = 0
    i = 0
    n = len(tokens)
    while i < n:
        tok = tokens[i]
        if tok.kind == "nl":
            lines.append(_render_tokens(tokens, start, i))
            start = i + 1
            i += 1
            continue

        current = _render_tokens(tokens, start, i)
        candidate = _render_tokens(tokens, start, i + 1)
        if i == start or not current.strip() or measure(candidate) <= max_width:
            i += 1
            continue

        # Overflow before token i. Pair-boundary preference for bare Han runs:
        # if the overflow token and the previous token are both single Han
        # chars and the trailing singleton-Han run on the line is odd, move the
        # break one token earlier so the finished line ends at an even Han
        # boundary and the two-character rhythm is preserved.
        if (
            tok.kind == "han"
            and len(tok.text) == 1
            and i - 1 > start
            and tokens[i - 1].kind == "han"
            and len(tokens[i - 1].text) == 1
        ):
            run_len = 0
            j = i - 1
            while j >= start and tokens[j].kind == "han" and len(tokens[j].text) == 1:
                run_len += 1
                j -= 1
            if run_len % 2 == 1:
                lines.append(_render_tokens(tokens, start, i - 1))
                start = i - 1
                continue

        lines.append(current)
        start = i
    lines.append(_render_tokens(tokens, start, n))
    return lines


def wrap_cjk(
    draw: ImageDraw.ImageDraw,
    text: str,
    font: ImageFont.ImageFont,
    max_width: int,
) -> list[str]:
    """Wrap ``text`` to ``max_width`` pixels using the loaded Pillow font.

    See :func:`wrap_text` for the breaking rules (ASCII words stay intact,
    Chinese breaks prefer punctuation/spaces/interpunct and protected
    two-character words).
    """
    return wrap_text(text, int(max_width), lambda line: text_width(draw, line, font))


def draw_text_block(
    draw: ImageDraw.ImageDraw,
    text: str,
    xy: tuple[int, int],
    font: ImageFont.ImageFont,
    fill: tuple[int, int, int],
    max_width: int | None = None,
    line_gap: int = 12,
) -> int:
    x, y = xy
    if max_width is None:
        draw.text((x, y), text, font=font, fill=fill)
        return y + font.size
    lines = wrap_cjk(draw, text, font, max_width)
    for line in lines:
        draw.text((x, y), line, font=font, fill=fill)
        y += font.size + line_gap
    return y - line_gap


def rounded_pill(
    draw: ImageDraw.ImageDraw,
    xy: tuple[int, int, int, int],
    fill: tuple[int, int, int, int] | None,
    outline: tuple[int, int, int, int] | None = None,
    width: int = 2,
    radius: int | None = None,
) -> None:
    x0, y0, x1, y1 = xy
    r = radius if radius is not None else (y1 - y0) // 2
    draw.rounded_rectangle(xy, radius=r, fill=fill, outline=outline, width=width)


# --------------------------------------------------------------------------- #
# Backgrounds and frames
# --------------------------------------------------------------------------- #

def gradient_bg(size: tuple[int, int], top=BG_TOP, bottom=BG_BOTTOM) -> Image.Image:
    w, h = size
    column = Image.new("RGB", (1, h))
    px = column.load()
    for y in range(h):
        t = y / max(1, h - 1)
        px[0, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))  # type: ignore
    return column.resize((w, h), Image.Resampling.BILINEAR)


def add_glows(canvas: Image.Image) -> None:
    w, h = canvas.size
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse((-w * 0.18, -h * 0.28, w * 0.5, h * 0.55), fill=ACCENT + (38,))
    d.ellipse((w * 0.62, h * 0.55, w * 1.2, h * 1.25), fill=(124, 108, 255, 40))
    d.ellipse((w * 0.35, -h * 0.2, w * 0.9, h * 0.35), fill=(120, 190, 255, 30))
    layer = layer.filter(ImageFilter.GaussianBlur(120))
    canvas.alpha_composite(layer)


def decorative_rings(canvas: Image.Image, box: tuple[int, int, int, int]) -> None:
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    for r, alpha, width in ((760, 26, 6), (620, 34, 4), (480, 22, 3)):
        d.ellipse((cx - r, cy - r, cx + r, cy + r), outline=ACCENT + (alpha,), width=width)
    canvas.alpha_composite(layer)


def cover_fit(image: Image.Image, box_w: int, box_h: int) -> Image.Image:
    """Scale image to cover box, center-crop to exact box size."""
    src_w, src_h = image.size
    scale = max(box_w / src_w, box_h / src_h)
    new_w, new_h = max(1, round(src_w * scale)), max(1, round(src_h * scale))
    resized = image.resize((new_w, new_h), Image.Resampling.LANCZOS)
    left = (new_w - box_w) // 2
    top = (new_h - box_h) // 2
    return resized.crop((left, top, left + box_w, top + box_h))


def contain_fit(image: Image.Image, box_w: int, box_h: int) -> tuple[Image.Image, tuple[int, int]]:
    """Scale the whole image uniformly so it fits INSIDE the box (no crop).

    Returns the resized image and its ``(width, height)``. The caller centres
    it in the frame; every edge of the source screenshot stays visible.
    """
    src_w, src_h = image.size
    scale = min(box_w / src_w, box_h / src_h)
    new_w = max(1, round(src_w * scale))
    new_h = max(1, round(src_h * scale))
    return image.resize((new_w, new_h), Image.Resampling.LANCZOS), (new_w, new_h)


def _soft_rounded_shadow(
    canvas: Image.Image,
    box: tuple[int, int, int, int],
    radius: int,
    *,
    offset_y: int = 24,
    blur: int = 34,
    alpha: int = 92,
) -> None:
    """Paint one blurred dark rounded-rect shadow under ``box``."""
    x0, y0, x1, y1 = box
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(layer)
    sd.rounded_rectangle(
        (x0, y0 + offset_y, x1, y1 + offset_y),
        radius=radius,
        fill=(31, 36, 48, alpha),
    )
    layer = layer.filter(ImageFilter.GaussianBlur(blur))
    canvas.alpha_composite(layer)


def rounded_frame(
    canvas: Image.Image,
    content: Image.Image,
    box: tuple[int, int, int, int],
    radius: int,
    shadow: bool = True,
    highlight: bool = True,
) -> tuple[int, int, int, int]:
    """Composite ``content`` into ``box`` as a complete, uncropped frame.

    The screenshot is always scaled by its full aspect ratio (contain fit)
    and centred; the frame geometry hugs the fitted content rect. The edge
    treatment is a soft blurred shadow plus a semi-transparent white glass
    highlight — never a dark/grey solid stroke. Returns the actual content
    rect ``(x0, y0, x1, y1)`` used for the image.
    """
    x0, y0, x1, y1 = box
    w, h = max(1, x1 - x0), max(1, y1 - y0)
    fitted, (fw, fh) = contain_fit(content.convert("RGBA"), w, h)
    px = x0 + (w - fw) // 2
    py = y0 + (h - fh) // 2
    content_box = (px, py, px + fw, py + fh)
    frame_radius = max(8, min(radius, fw // 2, fh // 2))

    if shadow:
        # Two soft shadows (tight + wide) give a gentle floating depth.
        _soft_rounded_shadow(canvas, content_box, frame_radius,
                              offset_y=12, blur=18, alpha=58)
        _soft_rounded_shadow(canvas, content_box, frame_radius,
                              offset_y=26, blur=38, alpha=88)

    mask = Image.new("L", (fw, fh), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, fw, fh), radius=frame_radius, fill=255)
    canvas.paste(fitted, (px, py), mask)

    if highlight:
        hd = ImageDraw.Draw(canvas)
        # Semi-transparent white outer highlight (the glass rim).
        hd.rounded_rectangle(
            content_box, radius=frame_radius, outline=(255, 255, 255, 190), width=4
        )
        # Fainter inner white hairline for a crisp glass edge; still white,
        # never a dark/grey solid line.
        hd.rounded_rectangle(
            (px + 3, py + 3, px + fw - 3, py + fh - 3),
            radius=max(4, frame_radius - 3),
            outline=(255, 255, 255, 96),
            width=2,
        )
    return content_box


def aspect_fit_box(
    area: tuple[int, int, int, int], image_size: tuple[int, int]
) -> tuple[int, int, int, int]:
    """Largest box inside ``area`` with the same aspect ratio as the image.

    Used for the JVM-rendered 16:9-ish screens so the glass frame matches the
    capture and ``rounded_frame``'s cover fit crops nothing meaningful.
    """
    ax0, ay0, ax1, ay1 = area
    aw, ah = ax1 - ax0, ay1 - ay0
    iw, ih = image_size
    image_ar = iw / max(1, ih)
    area_ar = aw / max(1, ah)
    if area_ar > image_ar:
        fh = ah
        fw = round(fh * image_ar)
    else:
        fw = aw
        fh = round(fw / image_ar)
    x0 = ax0 + (aw - fw) // 2
    y0 = ay0 + (ah - fh) // 2
    return (x0, y0, x0 + fw, y0 + fh)


SCHEMATIC_NOTICE = "当前为示意界面 · 非真实截图"


def draw_schematic_badge(
    canvas: Image.Image, font_path: Path | None, *, right: int, top: int
) -> None:
    """Stamp the fallback notice on artwork built from the schematic mock."""
    d = ImageDraw.Draw(canvas)
    font = load_font(30, 600, font_path)
    text_w = text_width(d, SCHEMATIC_NOTICE, font)
    pad_x, height = 28, 64
    width = int(text_w) + pad_x * 2
    x0 = right - width
    y0 = top
    fill = contrast_safe_badge_fill(INK + (235,), label="schematic notice badge")
    rounded_pill(d, (x0, y0, x0 + width, y0 + height), fill=fill, radius=height // 2)
    d.text((x0 + pad_x, y0 + 14), SCHEMATIC_NOTICE, font=font, fill=WHITE)


def draw_corner_badge(
    canvas: Image.Image,
    text: str,
    font_path: Path | None,
    *,
    right: int = W - 80,
    top: int = 60,
    fill: tuple[int, int, int] = ACCENT,
    label: str = "detail corner badge",
) -> tuple[int, int, int, int]:
    """Stamp a compact provenance pill (e.g. 「真实界面 · JVM 渲染」) at a
    top-right corner. White text is WCAG contrast-checked and the fill is
    darkened automatically when needed. Returns the pill box."""
    d = ImageDraw.Draw(canvas)
    font = load_font(30, 600, font_path)
    text_w = text_width(d, text, font)
    pad_x, height = 28, 62
    width = int(text_w) + pad_x * 2
    x0 = right - width
    y0 = top
    badge_fill = contrast_safe_badge_fill(fill + (235,), label=label)
    rounded_pill(d, (x0, y0, x0 + width, y0 + height), fill=badge_fill, radius=height // 2)
    d.text((x0 + pad_x, y0 + 13), text, font=font, fill=WHITE)
    return (x0, y0, x0 + width, y0 + height)


# --------------------------------------------------------------------------- #
# Built-in mock of the SpatialFiles two-window UI (placeholder screenshot)
# --------------------------------------------------------------------------- #

def render_mock_screenshot(w: int, h: int, font_path: Path | None = None) -> Image.Image:
    """Clean side-by-side mock of the SpatialFiles cabinet main window + preview window."""
    img = gradient_bg((w, h), (252, 253, 255), (238, 244, 255)).convert("RGBA")
    d = ImageDraw.Draw(img)
    s = h / 900.0  # proportional scale against the reference 900 px height

    def f(size: int, weight: int = 700) -> ImageFont.FreeTypeFont:
        return load_font(max(12, int(size * s)), weight, font_path)

    p = int(42 * s)

    def card(box: tuple[int, int, int, int], radius: int, fill=(255, 255, 255, 252),
             outline=(214, 226, 250, 255), width: int = 2) -> None:
        # Soft shadow.
        sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
        sd = ImageDraw.Draw(sh)
        sd.rounded_rectangle(
            (box[0], box[1] + int(18 * s), box[2], box[3] + int(18 * s)),
            radius=radius, fill=(31, 36, 48, 70),
        )
        sh = sh.filter(ImageFilter.GaussianBlur(int(22 * s)))
        img.alpha_composite(sh)
        d.rounded_rectangle(box, radius=radius, fill=fill,
                            outline=outline, width=max(1, int(width * s)))

    # ---- Main window (left, ~64% width) ----
    main_box = (p, p, int(w * 0.635), h - p)
    mx0, my0, mx1, my1 = main_box
    card(main_box, int(34 * s))

    # Chrome dots + title.
    dot_y = my0 + int(36 * s)
    for i, color in enumerate(((255, 95, 86), (255, 189, 46), (39, 201, 63))):
        dx = mx0 + int(36 * s) + i * int(42 * s)
        dr = int(11 * s)
        d.ellipse((dx - dr, dot_y - dr, dx + dr, dot_y + dr), fill=color)
    d.text((mx0 + int(180 * s), dot_y - int(19 * s)),
           "SpatialFiles · 空间文件柜", font=f(26, 600), fill=INK_MUTED)

    inner_x = mx0 + int(44 * s)
    inner_w = mx1 - mx0 - int(88 * s)
    cy = my0 + int(128 * s)
    d.text((inner_x, cy), "空间文件柜", font=f(82, 700), fill=INK)
    cy += int(108 * s)
    cy_end = draw_text_block(
        d, "白色液态玻璃文件柜：SAF / U 盘 / GazeDrop 来源，主窗与独立预览窗实时同步。",
        (inner_x, cy), f(29, 400), INK_SECONDARY, max_width=inner_w, line_gap=int(10 * s),
    )
    cy = cy_end + int(40 * s)

    # Counter card with number and CTA.
    counter_h = int(236 * s)
    counter_box = (inner_x, cy, mx1 - int(44 * s), cy + counter_h)
    d.rounded_rectangle(counter_box, radius=int(26 * s), fill=(242, 245, 250, 255),
                        outline=(222, 230, 246, 255), width=max(1, int(2 * s)))
    d.text((counter_box[0] + int(34 * s), counter_box[1] + int(26 * s)),
           "当前目录项目", font=f(29, 600), fill=INK_SECONDARY)
    d.text((counter_box[0] + int(30 * s), counter_box[1] + int(66 * s)),
           "12", font=f(104, 700), fill=ACCENT)
    btn_font = f(32, 700)
    btn_text = "打开预览"
    btn_w = int(text_width(d, btn_text, btn_font)) + int(88 * s)
    btn_h = int(92 * s)
    btn_box = (counter_box[2] - btn_w - int(30 * s),
               counter_box[1] + (counter_h - btn_h) // 2,
               counter_box[2] - int(30 * s),
               counter_box[1] + (counter_h + btn_h) // 2)
    rounded_pill(d, btn_box,
                 fill=contrast_safe_badge_fill(ACCENT, label="mock counter CTA"),
                 radius=btn_h // 2)
    d.text((btn_box[0] + int(44 * s), btn_box[1] + int(22 * s)),
           btn_text, font=btn_font, fill=WHITE)

    # ---- Second window (right, ~33% width, slightly inset vertically) ----
    comp_box = (int(w * 0.672), p + int(56 * s), w - p, h - p - int(56 * s))
    cx0, cy0, cx1, cy1 = comp_box
    card(comp_box, int(30 * s), outline=ACCENT + (130,), width=3)
    c_inner = cx0 + int(36 * s)
    c_w = cx1 - cx0 - int(72 * s)
    d.text((c_inner, cy0 + int(44 * s)), "独立预览窗", font=f(42, 700), fill=INK)
    d.text((c_inner, cy0 + int(112 * s)), "Preview window", font=f(26, 600), fill=INK_MUTED)
    d.text((c_inner, cy0 + int(196 * s)), "12", font=f(104, 700), fill=ACCENT)
    d.text((c_inner, cy0 + int(330 * s)), "传输状态实时同步", font=f(27, 400), fill=INK_SECONDARY)
    close_font = f(28, 700)
    close_text = "关闭预览窗"
    close_w = int(text_width(d, close_text, close_font)) + int(64 * s)
    close_h = int(76 * s)
    close_box = (c_inner, cy1 - close_h - int(40 * s), c_inner + close_w, cy1 - int(40 * s))
    rounded_pill(d, close_box,
                 fill=contrast_safe_badge_fill(ACCENT, label="mock second-window CTA"),
                 radius=close_h // 2)
    d.text((close_box[0] + int(32 * s), close_box[1] + int(17 * s)),
           close_text, font=close_font, fill=WHITE)
    return img


# --------------------------------------------------------------------------- #
# Poster / detail / square compositions
# --------------------------------------------------------------------------- #

def make_wide_poster(screenshot: Image.Image | None, font_path: Path | None,
                     title_zh: str, title_en: str, subtitle: str,
                     schematic: bool = False, *,
                     brand_badge: str = DEFAULT_BRAND_BADGE,
                     footer: str = DEFAULT_FOOTER,
                     frame_caption: str = DEFAULT_FRAME_CAPTION,
                     chips: tuple[str, ...] = DEFAULT_FEATURE_CHIPS) -> Image.Image:
    canvas = gradient_bg((W, H)).convert("RGBA")
    add_glows(canvas)
    d = ImageDraw.Draw(canvas)

    font_badge = load_font(34, 600, font_path)
    font_title = load_font(168, 700, font_path)
    font_title_en = load_font(104, 700, font_path)
    font_sub = load_font(42, 400, font_path)
    font_chip = load_font(32, 600, font_path)
    font_footer = load_font(30, 400, font_path)

    left_x = 150
    # Badge pill. The fill is contrast-checked and automatically darkened so
    # the white label always measures >= 4.5:1 (the measured ratio is logged).
    badge_text = brand_badge
    bw = text_width(d, badge_text, font_badge) + 64
    badge_fill = contrast_safe_badge_fill(ACCENT, label="top brand badge")
    rounded_pill(d, (left_x, 132, left_x + int(bw), 206), fill=badge_fill, radius=37)
    d.text((left_x + 32, 146), badge_text, font=font_badge, fill=WHITE)

    # Titles.
    d.text((left_x - 6, 250), title_zh, font=font_title, fill=INK)
    d.text((left_x, 470), title_en, font=font_title_en, fill=ACCENT)

    # Subtitle (kept short so it stays above the feature chips).
    draw_text_block(d, subtitle, (left_x, 648), font_sub, INK_SECONDARY,
                    max_width=1020, line_gap=14)

    # Feature chips (v1.0 scope; auto-wrapped to as many rows as needed).
    cx = left_x
    cy = 900
    for chip in chips:
        cw = int(text_width(d, chip, font_chip)) + 56
        ch = 72
        if cx + cw > 1180:
            cx = left_x
            cy += 92
        rounded_pill(d, (cx, cy, cx + cw, cy + ch), fill=(255, 255, 255, 235),
                     outline=(210, 222, 246, 255), width=2, radius=36)
        d.text((cx + 28, cy + 16), chip, font=font_chip, fill=INK)
        cx += cw + 24

    d.text((left_x, 1300), footer,
           font=font_footer, fill=INK_MUTED)

    # Right-side glass frame with screenshot/mock. The frame box is matched to
    # the source aspect and rounded_frame() then contain-fits the whole image,
    # so screenshots of any ratio are scaled in full and never cropped.
    frame_area = (1230, 300, 2420, 1080)
    shot = screenshot if screenshot is not None else render_mock_screenshot(
        frame_area[2] - frame_area[0], frame_area[3] - frame_area[1], font_path
    )
    frame_box = aspect_fit_box(frame_area, shot.size)
    decorative_rings(canvas, (1180, 240, 2470, 1140))
    rounded_frame(canvas, shot, frame_box, radius=44)

    # Floating caption pill under the frame: Accent blue (WCAG-safe white text)
    # with auto width — never a near-black template pill.
    cap_font = load_font(34, 600, font_path)
    cap_w = int(text_width(d, frame_caption, cap_font)) + 64
    cap_h = 70
    cap_x0 = 1230
    cap_y0 = 1110
    caption_fill = contrast_safe_badge_fill(ACCENT, label="frame caption pill")
    rounded_pill(d, (cap_x0, cap_y0, cap_x0 + cap_w, cap_y0 + cap_h),
                 fill=caption_fill, radius=cap_h // 2)
    d.text((cap_x0 + 32, cap_y0 + 13), frame_caption, font=cap_font, fill=WHITE)

    if schematic:
        draw_schematic_badge(canvas, font_path, right=W - 150, top=64)

    return canvas.convert("RGB")


def make_detail(screenshot: Image.Image | None, font_path: Path | None,
                caption_zh: str, caption_en: str,
                schematic: bool = False, *,
                description: str | None = None,
                badge_text: str | None = None,
                badge_fill: tuple[int, int, int] = ACCENT) -> Image.Image:
    """One 2560x1440 detail card: short Chinese title, English tag line, an
    optional one-sentence plain-language description, the aspect-matched
    screenshot frame and a corner provenance badge."""
    canvas = gradient_bg((W, H), (255, 255, 255), (228, 238, 255)).convert("RGBA")
    add_glows(canvas)
    d = ImageDraw.Draw(canvas)
    font_cap = load_font(88, 700, font_path)
    font_cap_en = load_font(40, 700, font_path)
    font_desc = load_font(38, 400, font_path)
    d.text((110, 56), caption_zh, font=font_cap, fill=INK)
    d.text((114, 166), caption_en, font=font_cap_en, fill=ACCENT)
    if description:
        draw_text_block(
            d, description, (114, 222), font_desc, INK_SECONDARY,
            max_width=2300, line_gap=10,
        )

    frame_area = (80, 330, 2480, 1360)
    shot = screenshot if screenshot is not None else render_mock_screenshot(
        frame_area[2] - frame_area[0], frame_area[3] - frame_area[1], font_path
    )
    frame_box = aspect_fit_box(frame_area, shot.size)
    rounded_frame(canvas, shot, frame_box, radius=40)
    if badge_text:
        draw_corner_badge(
            canvas, badge_text, font_path, right=W - 80, top=58,
            fill=badge_fill, label="detail corner badge",
        )
    elif schematic:
        draw_schematic_badge(canvas, font_path, right=W - 80, top=H - 72)
    return canvas.convert("RGB")


def make_square_poster(icon: Image.Image | None, font_path: Path | None,
                       title_zh: str, title_en: str, *,
                       tagline: str = DEFAULT_SQUARE_TAGLINE,
                       chips: tuple[str, ...] = DEFAULT_FEATURE_CHIPS) -> Image.Image:
    """1024x1024 Space Program square poster: app icon, bilingual title, a
    one-line value tagline and the same short feature chips re-flowed into
    centered rows (the square syncs the wide poster's user-facing copy)."""
    canvas = gradient_bg((SQUARE, SQUARE), (255, 255, 255), (226, 237, 255)).convert("RGBA")
    add_glows(canvas)
    d = ImageDraw.Draw(canvas)

    icon_size = 380
    icon_x = (SQUARE - icon_size) // 2
    icon_y = 92
    if icon is not None:
        icon_img = cover_fit(icon.convert("RGBA"), icon_size, icon_size)
        mask = Image.new("L", (icon_size, icon_size), 0)
        ImageDraw.Draw(mask).rounded_rectangle(
            (0, 0, icon_size, icon_size), radius=92, fill=255
        )
        # Soft shadow under icon.
        sh = Image.new("RGBA", (SQUARE, SQUARE), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sh)
        sd.rounded_rectangle(
            (icon_x, icon_y + 26, icon_x + icon_size, icon_y + icon_size + 26),
            radius=92, fill=(31, 36, 48, 80),
        )
        sh = sh.filter(ImageFilter.GaussianBlur(28))
        canvas.alpha_composite(sh)
        canvas.paste(icon_img, (icon_x, icon_y), mask)

    font_title = load_font(96, 700, font_path)
    font_en = load_font(52, 700, font_path)
    font_tag = load_font(32, 400, font_path)
    font_chip = load_font(26, 600, font_path)

    zh_w = text_width(d, title_zh, font_title)
    d.text(((SQUARE - zh_w) / 2, 520), title_zh, font=font_title, fill=INK)
    en_w = text_width(d, title_en, font_en)
    d.text(((SQUARE - en_w) / 2, 648), title_en, font=font_en, fill=ACCENT)

    # Centered tagline (CJK-wrapped if a future copy line is longer).
    tag_lines = wrap_cjk(d, tagline, font_tag, SQUARE - 140)
    tag_y = 742
    for line in tag_lines:
        line_w = text_width(d, line, font_tag)
        d.text(((SQUARE - line_w) / 2, tag_y), line, font=font_tag, fill=INK_SECONDARY)
        tag_y += font_tag.size + 8

    # Chips flow into centered rows no wider than 940 px.
    chip_h = 50
    pad_x = 24
    gap = 14
    max_row_w = SQUARE - 84
    rows: list[list[tuple[str, int]]] = []
    current: list[tuple[str, int]] = []
    row_w = 0
    for chip in chips:
        cw = int(text_width(d, chip, font_chip)) + pad_x * 2
        added = cw + (gap if current else 0)
        if current and row_w + added > max_row_w:
            rows.append(current)
            current = []
            row_w = 0
            added = cw
        current.append((chip, cw))
        row_w += added
    if current:
        rows.append(current)

    chip_y = 856
    for row in rows:
        total_w = sum(cw for _, cw in row) + gap * (len(row) - 1)
        cx = (SQUARE - total_w) // 2
        for chip, cw in row:
            rounded_pill(
                d, (cx, chip_y, cx + cw, chip_y + chip_h),
                fill=(255, 255, 255, 235),
                outline=(210, 222, 246, 255), width=2, radius=chip_h // 2,
            )
            d.text((cx + pad_x, chip_y + 11), chip, font=font_chip, fill=INK)
            cx += cw + gap
        chip_y += chip_h + 12
    return canvas.convert("RGB")


def save_jpg_limited(image: Image.Image, path: Path, max_bytes: int) -> int:
    quality = 90
    while quality >= 55:
        buf = io.BytesIO()
        image.save(buf, format="JPEG", quality=quality, optimize=True)
        data = buf.getvalue()
        if len(data) <= max_bytes or quality == 55:
            path.write_bytes(data)
            return len(data)
        quality -= 5
    raise RuntimeError("could not compress JPEG under limit")


def discover_real_screens(root: Path) -> dict[str, Path]:
    """Map ``store/screens/real-*.png`` file names to paths (JVM renders)."""
    screens_dir = root / "store" / "screens"
    if not screens_dir.is_dir():
        return {}
    return {
        path.name: path
        for path in sorted(screens_dir.glob("real-*.png"))
        if path.is_file()
    }


def pick_real_screen(screens: dict[str, Path], *preferred: str) -> Path | None:
    """Pick the first existing canonical role name, else any real-*.png."""
    for name in preferred:
        path = screens.get(name)
        if path is not None:
            return path
    return next(iter(screens.values()), None)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate SpatialFiles poster/detail/square JPGs.")
    default_root = Path(__file__).resolve().parent.parent
    parser.add_argument("--root", type=Path, default=default_root)
    parser.add_argument("--out-dir", type=Path, default=None, help="Output directory (default: <root>/store)")
    parser.add_argument("--screenshot", type=Path, default=None, help="Real screenshot PNG/JPG (any size)")
    parser.add_argument("--font", type=Path, default=None, help="TTF/OTF font (default: bundled Noto Sans SC)")
    parser.add_argument("--title", default="空间文件柜", help="Chinese title")
    parser.add_argument("--title-en", default="SpatialFiles", help="English title")
    parser.add_argument(
        "--subtitle",
        default=DEFAULT_SUBTITLE,
        help="Wide poster body copy (plain user-value language, no dev terms)",
    )
    parser.add_argument(
        "--caption", default=DEFAULT_DETAIL_SPECS[0].title_zh,
        help="detail-1 Chinese title (detail-2..4 use DEFAULT_DETAIL_SPECS)",
    )
    parser.add_argument(
        "--caption-en", default=DEFAULT_DETAIL_SPECS[0].title_en,
        help="detail-1 English tag line",
    )
    parser.add_argument("--brand-badge", default=DEFAULT_BRAND_BADGE, help="Top brand pill text")
    parser.add_argument("--repo-url", default=DEFAULT_REPO_URL, help="Public repository URL used in the footer")
    parser.add_argument("--footer", default=None, help="Footer line (default: derived from --repo-url)")
    parser.add_argument("--frame-caption", default=DEFAULT_FRAME_CAPTION, help="Caption pill under the hero frame")
    args = parser.parse_args(argv)

    root = args.root.resolve()
    out_dir = (args.out_dir or (root / "store")).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    font_path = args.font.resolve() if args.font else None
    footer = args.footer or footer_from_repo_url(args.repo_url)

    override_shot: Image.Image | None = None
    if args.screenshot is not None:
        shot_path = args.screenshot.resolve()
        if not shot_path.exists():
            print(f"ERROR: screenshot not found: {shot_path}", file=sys.stderr)
            return 2
        override_shot = Image.open(shot_path)
        print(f"[..] using --screenshot {shot_path} ({override_shot.size}) for poster + all details")

    real_screens: dict[str, Path] = (
        {} if override_shot is not None else discover_real_screens(root)
    )

    # ---- Wide poster hero ------------------------------------------------- #
    schematic = False
    if override_shot is not None:
        screenshot: Image.Image | None = override_shot
    else:
        hero_path = pick_real_screen(
            real_screens,
            "real-cabinet-zh.png",
            "real-cabinet-en.png",
            "real-first-run-zh.png",
            "real-smb-form-zh.png",
        )
        if hero_path is not None:
            screenshot = Image.open(hero_path)
            print(f"[..] poster hero <- {hero_path.relative_to(root)} ({screenshot.size})")
            print("[..] compositing real Compose screens rendered on the JVM (store/screens/real-*.png)")
        else:
            screenshot = None
            schematic = True
            print("[WARN] 未找到 store/screens/real-*.png；退回内置 SpatialFiles 示意画法（当前为示意界面）。")
            print("       生成真实截图：JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 "
                  "ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew :app:recordStoreScreens")

    poster = make_wide_poster(
        screenshot, font_path, args.title, args.title_en, args.subtitle,
        schematic=schematic,
        brand_badge=args.brand_badge,
        footer=footer,
        frame_caption=args.frame_caption,
        chips=DEFAULT_FEATURE_CHIPS,
    )

    # ---- Four detail cards (detail-1..detail-4) -------------------------- #
    detail_outputs: list[tuple[Image.Image, Path, int]] = []
    for index, spec in enumerate(DEFAULT_DETAIL_SPECS):
        # detail-1 keeps the historical --caption / --caption-en CLI overrides.
        title_zh = args.caption if index == 0 else spec.title_zh
        title_en = args.caption_en if index == 0 else spec.title_en

        if override_shot is not None:
            card_shot: Image.Image | None = override_shot
            badge_text = REAL_SCREEN_BADGE
            card_schematic = False
        else:
            source_path = pick_real_screen(real_screens, *spec.sources)
            if source_path is not None:
                card_shot = Image.open(source_path)
                badge_text = REAL_SCREEN_BADGE
                card_schematic = False
                print(f"[..] {spec.filename} <- {source_path.relative_to(root)} ({card_shot.size})")
            else:
                card_shot = None
                badge_text = SCHEMATIC_BADGE
                card_schematic = True
                print(
                    f"[WARN] {spec.filename} 缺少候选截图 {spec.sources[0]}；"
                    "退回内置示意画法并加盖「示意」角标。"
                )

        detail = make_detail(
            card_shot, font_path, title_zh, title_en,
            card_schematic,
            description=spec.description,
            badge_text=badge_text,
        )
        detail_outputs.append((detail, out_dir / spec.filename, DETAIL_MAX_JPG_BYTES))

    icon = None
    for candidate in (root / "store/icon-1024.jpg",
                     root / "app/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png"):
        if candidate.exists():
            icon = Image.open(candidate)
            break
    square = make_square_poster(
        icon, font_path, args.title, args.title_en,
        tagline=DEFAULT_SQUARE_TAGLINE, chips=DEFAULT_FEATURE_CHIPS,
    )

    outputs: list[tuple[Image.Image, Path, tuple[int, int], int]] = [
        (poster, out_dir / "poster-2560x1440.jpg", (W, H), MAX_JPG_BYTES),
        *[
            (image, path, (W, H), max_bytes)
            for image, path, max_bytes in detail_outputs
        ],
        (square, out_dir / "square-poster-1024.jpg", (SQUARE, SQUARE), MAX_JPG_BYTES),
    ]
    ok = True
    for image, path, expected_size, max_bytes in outputs:
        nbytes = save_jpg_limited(image, path, max_bytes)
        with Image.open(path) as check:
            size_ok = check.size == expected_size
        size_ok = size_ok and nbytes <= max_bytes
        ok = ok and size_ok
        try:
            shown_path: Path | str = path.relative_to(root)
        except ValueError:
            # --out-dir may point outside --root (e.g. a /tmp verification run).
            shown_path = path
        print(f"[{'ok' if size_ok else 'FAIL'}] {shown_path} "
              f"{expected_size[0]}x{expected_size[1]} JPEG {nbytes // 1024} KiB "
              f"(limit {max_bytes // (1024 * 1024)} MiB)")
    if not ok:
        print("ERROR: poster pipeline verification failed.", file=sys.stderr)
        return 1
    if schematic:
        print("Poster pipeline complete with the built-in schematic mock（当前为示意界面）; "
              "run :app:recordStoreScreens and re-run this script to ship real screens.")
    else:
        print("Poster pipeline complete: poster, detail-1..4 and square use the real JVM-rendered Compose screens.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
