#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
test_make_poster.py — tools/make_poster.py 的三类商店图修复测试：

1. WCAG 对比度计算与徽章底色自动压暗（白字 >= 4.5:1）+ 实测值打印；
2. 中文断行规则（ASCII 单词不拆、标点/空格/间隔号后优先断、不可拆双字词
   词表 + 每 2 个汉字边界偏好）；
3. 相框 contain 完整缩放（不裁边）与半透明白高光/柔和阴影路径。

纯断行核心 wrap_text 只依赖一个 measure 回调，测试用确定性的计数度量器，
不需要字体；但 make_poster.py 在导入期要求 Pillow（缺失时打印安装提示并
SystemExit(2)），因此与 test_make_icon.py 一样：系统 python3 -I（无 Pillow）
下整个模块 skip，仓内 .venv 的解释器下完整运行：

    python3 -I -m unittest discover -s tools -p 'test_*.py'
    .venv/bin/python -I -m unittest discover -s tools -p 'test_*.py' -v
"""

from __future__ import annotations

import io
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
STARTER_ROOT = TOOLS_DIR.parent
sys.path.insert(0, str(TOOLS_DIR))

try:
    from PIL import Image, ImageDraw

    HAS_PIL = True
except ImportError:  # pragma: no cover - stdlib-only interpreter path
    HAS_PIL = False

if HAS_PIL:
    import make_poster as mp  # noqa: E402


# ---------------------------------------------------------------------------
# 确定性度量器：汉字/全角标点宽 10，ASCII 宽 6，空格宽 4
# ---------------------------------------------------------------------------

def counting_measure(text: str) -> float:
    width = 0.0
    for ch in text:
        if mp.is_han_char(ch) or mp.is_cjk_punct_char(ch):
            width += 10
        elif ch == " ":
            width += 4
        else:
            width += 6
    return width


def assert_word_intact(testcase: unittest.TestCase, lines: list[str], word: str) -> None:
    """``word`` must appear whole on some line (never torn across lines)."""
    testcase.assertTrue(
        any(word in line for line in lines),
        msg=f"word {word!r} was split across lines: {lines!r}",
    )


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class ContrastTests(unittest.TestCase):
    def test_extremes_and_known_brand_pair(self) -> None:
        self.assertAlmostEqual(mp.contrast_ratio((255, 255, 255), (0, 0, 0)), 21.0, places=2)
        self.assertAlmostEqual(mp.contrast_ratio((128, 128, 128), (128, 128, 128)), 1.0, places=6)
        # Template brand ACCENT #2E5BFF with white text measures ~5.18:1.
        ratio = mp.contrast_ratio(mp.WHITE, mp.ACCENT)
        self.assertGreaterEqual(ratio, 4.5)
        self.assertAlmostEqual(ratio, 5.18, delta=0.05)

    def test_relative_luminance_white_and_black(self) -> None:
        self.assertAlmostEqual(mp.relative_luminance((255, 255, 255)), 1.0, places=6)
        self.assertAlmostEqual(mp.relative_luminance((0, 0, 0)), 0.0, places=6)

    def test_darken_leaves_already_safe_color_unchanged(self) -> None:
        safe, ratio = mp.darken_for_contrast(mp.ACCENT, mp.WHITE, 4.5)
        self.assertEqual(safe, mp.ACCENT)
        self.assertGreaterEqual(ratio, 4.5)

    def test_darken_pushes_light_badge_to_4_5(self) -> None:
        light = (120, 150, 255)  # #7896FF, white contrast only ~2.8:1
        before = mp.contrast_ratio(mp.WHITE, light)
        self.assertLess(before, 4.5)
        darkened, ratio = mp.darken_for_contrast(light, mp.WHITE, 4.5)
        self.assertGreaterEqual(ratio, 4.5)
        # Darkening is monotonic per channel (rounding may keep a channel equal).
        for old, new in zip(light, darkened):
            self.assertLessEqual(new, old)
        self.assertLess(mp.contrast_ratio(mp.WHITE, darkened), 21.0)

    def test_darken_converges_for_near_white(self) -> None:
        darkened, ratio = mp.darken_for_contrast((245, 245, 255), mp.WHITE, 4.5)
        self.assertGreaterEqual(ratio, 4.5)
        self.assertEqual(len(darkened), 3)

    def test_safe_badge_fill_preserves_alpha_and_logs_measurement(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            fill = mp.contrast_safe_badge_fill(
                (120, 150, 255, 200), label="unit-light-badge"
            )
        output = buf.getvalue()
        self.assertEqual(fill[3], 200)  # alpha preserved
        self.assertGreaterEqual(mp.contrast_ratio(mp.WHITE, fill[:3]), 4.5)
        self.assertIn("[contrast]", output)
        self.assertIn("unit-light-badge", output)
        self.assertIn(":1", output)
        self.assertIn("darkened", output)  # the failing path is reported

    def test_safe_badge_fill_reports_ok_for_brand_accent(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            fill = mp.contrast_safe_badge_fill(mp.ACCENT, label="unit-accent")
        output = buf.getvalue()
        self.assertEqual(fill[:3], mp.ACCENT)
        self.assertIn("OK", output)
        self.assertIn("5.18", output)


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class WrapTextRuleTests(unittest.TestCase):
    def wrap(self, text: str, width: int = 120, **kwargs) -> list[str]:
        return mp.wrap_text(text, width, counting_measure, **kwargs)

    def test_ascii_word_is_never_split(self) -> None:
        # The Latin run is wider than the whole width but must stay one token.
        lines = self.wrap("短 HelloWorld 长", width=40)
        assert_word_intact(self, lines, "HelloWorld")
        self.assertEqual(len([ln for ln in lines if "HelloWorld" in ln]), 1)

    def test_ascii_hyphenated_and_slash_words_stay_whole(self) -> None:
        lines = self.wrap("Multi-window ZH/EN 60dp", width=60)
        for word in ("Multi-window", "ZH/EN", "60dp"):
            assert_word_intact(self, lines, word)

    def test_break_preferred_after_cjk_punctuation(self) -> None:
        # 高频自动 = 40, ， = 10 -> exactly 50 fits; the next char overflows,
        # so the break lands right after the comma.
        lines = self.wrap("高频自动，低频手动", width=50)
        self.assertEqual(lines[0], "高频自动，")
        self.assertEqual(lines[1], "低频手动")
        self.assertTrue(lines[0].endswith("，"))

    def test_protected_word_gaopin_not_split_at_three_char_width(self) -> None:
        # Width fits exactly three CJK chars. The old per-char wrapper produced
        # ["高频自", "动"] and tore 自动 apart; the lexicon keeps both words.
        lines = self.wrap("高频自动", width=30)
        self.assertEqual(lines, ["高频", "自动"])
        assert_word_intact(self, lines, "高频")
        assert_word_intact(self, lines, "自动")

    def test_protected_words_in_longer_run(self) -> None:
        lines = self.wrap("自动同步高频", width=30)
        self.assertEqual(lines, ["自动", "同步", "高频"])
        for word in ("自动", "同步", "高频"):
            assert_word_intact(self, lines, word)

    def test_pair_boundary_fallback_without_lexicon(self) -> None:
        # Unknown Han run with an empty unbreakable set: prefer breaks at even
        # Han-character boundaries -> ["甲乙", "丙丁"] at 3-char width.
        lines = mp.wrap_text("甲乙丙丁", 30, counting_measure, unbreakable=frozenset())
        self.assertEqual(lines, ["甲乙", "丙丁"])
        # At exactly 2-char width the same pair alignment holds.
        lines2 = mp.wrap_text("甲乙丙丁", 20, counting_measure, unbreakable=frozenset())
        self.assertEqual(lines2, ["甲乙", "丙丁"])

    def test_break_after_interpunct_and_space(self) -> None:
        # 甲乙(20) + space(4) + ·(10) + space(4) = 38 fits at width 40;
        # adding 丙 overflows -> break after the interpunct/space boundary.
        lines = self.wrap("甲乙 · 丙丁", width=40)
        self.assertEqual(lines[0].rstrip(), "甲乙 ·")
        self.assertIn("丙丁", lines[1])

    def test_hard_newline_is_respected(self) -> None:
        lines = self.wrap("第一行内容\n第二行内容", width=1000)
        self.assertEqual(lines, ["第一行内容", "第二行内容"])

    def test_default_lexicon_covers_template_copy_words(self) -> None:
        # The exact words called out in the task and the template subtitle must
        # be registered as atomic.
        for word in ("高频", "自动", "窗口", "协同", "同步", "独立", "第二窗口"):
            self.assertIn(word, mp.CJK_UNBREAKABLE_WORDS)

    def test_template_subtitle_keeps_independent_word_intact(self) -> None:
        subtitle = (
            "最小高质量 PICO Spatial Compose 模板：主窗口 + 独立第二窗口多窗协同，"
            "中英双语、减少透明度、60dp 热区与 R1001 图标管线。"
        )
        lines = self.wrap(subtitle, width=1020)
        # Counting measurer is not the real font metric, but the rule-level
        # guarantee holds: protected words are never torn.
        for word in ("独立", "第二窗口", "协同", "中英", "双语", "热区", "图标", "管线"):
            assert_word_intact(self, lines, word)
        # Every line stays within the measured width (greedy invariant).
        for line in lines:
            self.assertLessEqual(counting_measure(line), 1020 + 1e-6)


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class WrapCjkFontTests(unittest.TestCase):
    def test_real_font_keeps_protected_words_whole(self) -> None:
        font = mp.load_font(40, 700)
        image = Image.new("RGB", (16, 16), (255, 255, 255))
        draw = ImageDraw.Draw(image)
        lines = mp.wrap_cjk(draw, "高频自动同步", font, 130)
        # 40px CJK glyphs are ~40px wide; 130px fits ~3 chars but the atomic
        # two-char words (~80px) wrap as whole units.
        joined = "".join(lines)
        self.assertEqual(joined, "高频自动同步")
        for word in ("高频", "自动", "同步"):
            assert_word_intact(self, lines, word)
        for line in lines:
            self.assertLessEqual(mp.text_width(draw, line, font), 130 + 2)

    def test_real_font_template_subtitle_no_split_independent(self) -> None:
        font = mp.load_font(42, 400)
        image = Image.new("RGB", (16, 16), (255, 255, 255))
        draw = ImageDraw.Draw(image)
        subtitle = (
            "最小高质量 PICO Spatial Compose 模板：主窗口 + 独立第二窗口多窗协同，"
            "中英双语、减少透明度、60dp 热区与 R1001 图标管线。"
        )
        lines = mp.wrap_cjk(draw, subtitle, font, 1020)
        for word in ("独立", "第二窗口", "协同", "中英双语", "热区", "图标管线"):
            assert_word_intact(self, lines, word)
        # Regression for the shipped poster that broke 独立 as 独/立.
        for idx, line in enumerate(lines[:-1]):
            self.assertFalse(
                line.endswith("独") and lines[idx + 1].startswith("立"),
                msg=f"独立 split across lines: {lines!r}",
            )


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class FrameContainTests(unittest.TestCase):
    def test_contain_fit_preserves_aspect_and_never_crops(self) -> None:
        portrait = Image.new("RGBA", (100, 200), (255, 0, 0, 255))
        fitted, (fw, fh) = mp.contain_fit(portrait, 200, 200)
        self.assertEqual((fw, fh), (100, 200))  # height-constrained, whole image
        self.assertLessEqual(fw, 200)
        self.assertLessEqual(fh, 200)
        self.assertAlmostEqual(fw / fh, 100 / 200, delta=0.02)

        landscape = Image.new("RGBA", (400, 100), (0, 255, 0, 255))
        fitted2, (fw2, fh2) = mp.contain_fit(landscape, 200, 200)
        self.assertEqual((fw2, fh2), (200, 50))  # width-constrained

    def test_rounded_frame_shows_portrait_top_and_bottom_bands(self) -> None:
        # Portrait screenshot with distinctive bands inset from both edges.
        content = Image.new("RGBA", (200, 400), (240, 240, 245, 255))
        cd = ImageDraw.Draw(content)
        cd.rectangle((0, 6, 199, 18), fill=(255, 0, 0, 255))     # top band
        cd.rectangle((0, 382, 199, 394), fill=(0, 0, 255, 255))  # bottom band

        canvas = Image.new("RGBA", (800, 600), (235, 240, 255, 255))
        content_box = mp.rounded_frame(canvas, content, (100, 50, 700, 550), radius=30)
        px0, py0, px1, py1 = content_box
        # Contain of 200x400 into 600x500 -> 250x500, centred horizontally.
        self.assertEqual((px1 - px0, py1 - py0), (250, 500))
        self.assertEqual(py0, 50)
        self.assertEqual(py1, 550)

        rgb = canvas.convert("RGB")
        # The scaled top band (~y 6*1.25=7.5 -> canvas y ~58) and bottom band
        # (~y 382*1.25=477 -> canvas y ~527) must both be present at the
        # frame's horizontal centre. A cover crop would have discarded them.
        cx = (px0 + px1) // 2
        top_pixels = [rgb.getpixel((cx, y)) for y in range(py0 + 4, py0 + 22)]
        bottom_pixels = [rgb.getpixel((cx, y)) for y in range(py1 - 22, py1 - 4)]
        self.assertTrue(
            any(r > 200 and g < 120 and b < 120 for r, g, b in top_pixels),
            msg=f"top band missing after frame fit: {top_pixels}",
        )
        self.assertTrue(
            any(b > 200 and r < 120 and g < 120 for r, g, b in bottom_pixels),
            msg=f"bottom band missing after frame fit: {bottom_pixels}",
        )

    def test_rounded_frame_returns_content_box_within_frame_box(self) -> None:
        content = Image.new("RGBA", (300, 300), (10, 20, 30, 255))
        canvas = Image.new("RGBA", (1000, 800), (255, 255, 255, 255))
        box = (100, 100, 900, 700)  # 800x600 landscape area
        content_box = mp.rounded_frame(canvas, content, box, radius=40)
        x0, y0, x1, y1 = content_box
        self.assertGreaterEqual(x0, box[0])
        self.assertGreaterEqual(y0, box[1])
        self.assertLessEqual(x1, box[2])
        self.assertLessEqual(y1, box[3])
        # Square content is height-constrained: 600 tall -> 600x600.
        self.assertEqual((x1 - x0, y1 - y0), (600, 600))


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class PosterCompositionTests(unittest.TestCase):
    def test_make_wide_poster_and_detail_render_and_log_contrast(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            poster = mp.make_wide_poster(
                None, None, "你好，空间", "Hello Space",
                "高频自动协同：自动同步的多窗口模板，避免把高频词拆开。",
                schematic=False,
            )
            detail = mp.make_detail(
                None, None, "多窗口协同 · 状态实时同步",
                "Multi-window spatial app with synced state",
                schematic=False,
            )
        output = buf.getvalue()
        self.assertEqual(poster.size, (mp.W, mp.H))
        self.assertEqual(detail.size, (mp.W, mp.H))
        self.assertEqual(poster.mode, "RGB")
        # Every white-on-color badge reports a measured contrast line.
        self.assertIn("[contrast]", output)
        self.assertIn("top brand badge", output)
        self.assertIn("frame caption pill", output)
        self.assertRegex(output, r"= \d\.\d{2}:1")

    def test_wide_poster_accepts_portrait_screenshot_without_crop(self) -> None:
        portrait = Image.new("RGBA", (400, 800), (255, 255, 255, 255))
        draw = ImageDraw.Draw(portrait)
        draw.rectangle((0, 0, 399, 40), fill=(255, 0, 0, 255))
        draw.rectangle((0, 760, 399, 799), fill=(0, 0, 255, 255))
        buf = io.StringIO()
        with redirect_stdout(buf):
            poster = mp.make_wide_poster(
                portrait, None, "你好", "Hello", "测试副标题", schematic=False
            )
        self.assertEqual(poster.size, (2560, 1440))
        # The portrait frame is aspect-matched and fully inside the right area;
        # the red top band survives compositing somewhere in the frame region.
        rgb = poster
        found_red = False
        for y in range(300, 1080, 8):
            for x in range(1230, 2420, 16):
                r, g, b = rgb.getpixel((x, y))
                if r > 200 and g < 100 and b < 100:
                    found_red = True
                    break
            if found_red:
                break
        self.assertTrue(found_red, "portrait screenshot top edge was cropped")


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class BrandingTests(unittest.TestCase):
    """评审 #1/#13：海报默认品牌必须是 SpatialFiles，不得残留 VibeLab Starter / Hello Space。"""

    def test_default_branding_is_spatialfiles(self) -> None:
        self.assertIn("SPATIALFILES", mp.DEFAULT_BRAND_BADGE)
        self.assertIn("空间文件柜", mp.DEFAULT_BRAND_BADGE)
        self.assertTrue(mp.DEFAULT_REPO_URL.rstrip("/").endswith("github.com/Boulea7/spatialfiles-xr"))
        self.assertIn("spatialfiles-xr", mp.DEFAULT_FOOTER)
        for stale in ("VIBELAB", "VibeLab Starter", "vibelab-starter", "Hello Space", "你好，空间"):
            self.assertNotIn(stale, mp.DEFAULT_BRAND_BADGE)
            self.assertNotIn(stale, mp.DEFAULT_FOOTER)
            self.assertNotIn(stale, mp.DEFAULT_FRAME_CAPTION)

    def test_footer_derived_from_repo_url(self) -> None:
        footer = mp.footer_from_repo_url("https://github.com/Boulea7/spatialfiles-xr/")
        self.assertTrue(footer.startswith("github.com/Boulea7/spatialfiles-xr"))
        self.assertNotIn("https://", footer)

    def test_feature_chips_match_v1_scope_and_exclude_smb(self) -> None:
        joined = " ".join(mp.DEFAULT_FEATURE_CHIPS)
        # New user-facing value chips keep the shipped v1.0 themes.
        for required in ("GazeDrop", "ZIP", "PDF", "图片", "U 盘", "授权文件夹", "双语"):
            self.assertIn(required, joined)
        # 4-6 short chips.
        self.assertGreaterEqual(len(mp.DEFAULT_FEATURE_CHIPS), 4)
        self.assertLessEqual(len(mp.DEFAULT_FEATURE_CHIPS), 6)
        for chip in mp.DEFAULT_FEATURE_CHIPS:
            self.assertLessEqual(len(chip), 14, msg=f"chip too long: {chip!r}")
        # SMB 已按 §4.2 回退到 v1.1：v1.0 海报不得宣传 SMB/NAS。
        self.assertNotIn("SMB", joined)
        self.assertNotIn("NAS", joined)

    def test_default_store_copy_is_user_facing_without_dev_terms(self) -> None:
        # The rewritten poster body / chips / square tagline must not carry the
        # implementation vocabulary called out in the store-material task.
        copy_blob = "\n".join(
            (mp.DEFAULT_SUBTITLE, mp.DEFAULT_SQUARE_TAGLINE,
             *mp.DEFAULT_FEATURE_CHIPS,
             *(spec.description for spec in mp.DEFAULT_DETAIL_SPECS))
        )
        for banned in ("60dp", "热区", "五态", "降低透明度", "SAF", "SMB", "NAS",
                       "dp 热区", "Composition", "Roborazzi"):
            self.assertNotIn(banned, copy_blob, msg=f"dev term {banned!r} in store copy")
        # The suggested value directions are all present in the poster body.
        for required in ("头显", "U 盘", "GazeDrop", "一键打开", "ZIP", "PDF",
                         "不用切应用", "所有文件", "授权的文件夹"):
            self.assertIn(required, mp.DEFAULT_SUBTITLE,
                          msg=f"value point {required!r} missing from subtitle")

    def test_default_poster_renders_spatial_brand_with_contrast_log(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            poster = mp.make_wide_poster(
                None, None, "空间文件柜", "SpatialFiles",
                "SAF 授权访问 · U 盘 · GazeDrop · 预览 · 中英双语",
            )
        output = buf.getvalue()
        self.assertEqual(poster.size, (mp.W, mp.H))
        self.assertIn("top brand badge", output)
        self.assertIn("frame caption pill", output)
        # 默认徽章/胶囊都用 ACCENT（白字 5.18:1），不应触发压暗路径。
        self.assertIn("top brand badge: #FFFFFF text on #2E5BFF = 5.18:1 (>= 4.5) OK", output)


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class PosterCliTests(unittest.TestCase):
    def test_cli_generates_assets_and_prints_contrast(self) -> None:
        with tempfile.TemporaryDirectory(prefix="make-poster-cli-") as tmp:
            tmp_path = Path(tmp)
            shot = tmp_path / "portrait-shot.png"
            shot_im = Image.new("RGBA", (880, 1520), (250, 250, 252, 255))
            ImageDraw.Draw(shot_im).rectangle((0, 0, 879, 120), fill=(46, 91, 255, 255))
            shot_im.save(shot, format="PNG")
            out_dir = tmp_path / "store-out"
            proc = subprocess.run(
                [
                    sys.executable, "-I", str(TOOLS_DIR / "make_poster.py"),
                    "--out-dir", str(out_dir),
                    "--screenshot", str(shot),
                ],
                capture_output=True, text=True, timeout=180,
            )
            self.assertEqual(proc.returncode, 0, msg=proc.stderr + proc.stdout)
            self.assertIn("[contrast]", proc.stdout)
            self.assertIn("top brand badge", proc.stdout)
            expected_files = [
                ("poster-2560x1440.jpg", (2560, 1440), 5 * 1024 * 1024),
                ("detail-1.jpg", (2560, 1440), 4 * 1024 * 1024),
                ("detail-2.jpg", (2560, 1440), 4 * 1024 * 1024),
                ("detail-3.jpg", (2560, 1440), 4 * 1024 * 1024),
                ("detail-4.jpg", (2560, 1440), 4 * 1024 * 1024),
                ("square-poster-1024.jpg", (1024, 1024), 5 * 1024 * 1024),
            ]
            for name, size, limit in expected_files:
                path = out_dir / name
                self.assertTrue(path.is_file(), msg=f"missing {name}: {proc.stdout}")
                with Image.open(path) as im:
                    self.assertEqual(im.size, size, msg=name)
                self.assertLessEqual(path.stat().st_size, limit, msg=name)
            # The override screenshot feeds every detail card.
            self.assertIn("for poster + all details", proc.stdout)


@unittest.skipUnless(HAS_PIL, "Pillow 未安装；按 store/README.md 建 .venv 并安装 pillow 后运行")
class DetailSpecPipelineTests(unittest.TestCase):
    """Four detail cards: spec table, badge rendering and full main() run."""

    def test_detail_specs_are_four_unique_cards_with_copy_and_badge(self) -> None:
        specs = mp.DEFAULT_DETAIL_SPECS
        self.assertEqual(len(specs), 4)
        self.assertEqual(
            [spec.filename for spec in specs],
            ["detail-1.jpg", "detail-2.jpg", "detail-3.jpg", "detail-4.jpg"],
        )
        self.assertEqual(len({spec.filename for spec in specs}), 4)
        for spec in specs:
            self.assertTrue(spec.title_zh.strip(), msg=spec.filename)
            self.assertTrue(spec.title_en.strip(), msg=spec.filename)
            self.assertTrue(spec.description.strip(), msg=spec.filename)
            self.assertGreaterEqual(len(spec.sources), 1)
            self.assertEqual(spec.badge, mp.REAL_SCREEN_BADGE)
        # The three new cards map to the required topics.
        joined = " ".join(spec.title_zh + spec.description for spec in specs)
        for topic in ("PDF", "ZIP", "解压", "GazeDrop", "收件箱"):
            self.assertIn(topic, joined)

    def test_make_detail_renders_description_and_corner_badge(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            detail = mp.make_detail(
                None, None, "ZIP 浏览与解压", "Browse ZIP contents",
                description="目录一层层展开，也能一键全部解压。",
                badge_text=mp.REAL_SCREEN_BADGE,
            )
        output = buf.getvalue()
        self.assertEqual(detail.size, (mp.W, mp.H))
        self.assertEqual(detail.mode, "RGB")
        self.assertIn("detail corner badge", output)
        self.assertIn("5.18:1", output)  # ACCENT fill is contrast-safe as-is

    def test_make_square_poster_renders_tagline_and_chips(self) -> None:
        buf = io.StringIO()
        with redirect_stdout(buf):
            square = mp.make_square_poster(
                None, None, "空间文件柜", "SpatialFiles",
                tagline=mp.DEFAULT_SQUARE_TAGLINE, chips=mp.DEFAULT_FEATURE_CHIPS,
            )
        self.assertEqual(square.size, (mp.SQUARE, mp.SQUARE))
        self.assertEqual(square.mode, "RGB")

    def test_main_generates_four_details_from_real_screens(self) -> None:
        repo_root = TOOLS_DIR.parent
        with tempfile.TemporaryDirectory(prefix="make-poster-details-") as tmp:
            out_dir = Path(tmp) / "store"
            buf = io.StringIO()
            with redirect_stdout(buf):
                rc = mp.main(["--root", str(repo_root), "--out-dir", str(out_dir)])
            output = buf.getvalue()
            self.assertEqual(rc, 0, msg=output)
            for name in ("poster-2560x1440.jpg", "detail-1.jpg", "detail-2.jpg",
                         "detail-3.jpg", "detail-4.jpg", "square-poster-1024.jpg"):
                path = out_dir / name
                self.assertTrue(path.is_file(), msg=f"missing {name}: {output}")
            for name in ("detail-1.jpg", "detail-2.jpg", "detail-3.jpg", "detail-4.jpg"):
                path = out_dir / name
                with Image.open(path) as im:
                    self.assertEqual(im.size, (2560, 1440), msg=name)
                self.assertLessEqual(path.stat().st_size, mp.DETAIL_MAX_JPG_BYTES, msg=name)
            # The GazeDrop card must come from the dedicated real render.
            self.assertIn("detail-4.jpg <- store/screens/real-gazedrop-inbox-zh.png", output)
            self.assertIn("detail-2.jpg <- store/screens/real-preview-pdf-zh.png", output)
            # detail-3 uses the dedicated clean ZIP-tree focus render (the full
            # expanded tree in a taller W2 with the transfer card hidden); the
            # combined ZIP+transfers capture remains the fallback candidate.
            self.assertIn("detail-3.jpg <- store/screens/real-preview-zip-tree-zh.png", output)
            zip_spec = next(s for s in mp.DEFAULT_DETAIL_SPECS if s.filename == "detail-3.jpg")
            self.assertEqual(zip_spec.sources[0], "real-preview-zip-tree-zh.png")
            self.assertIn("real-preview-zip-zh.png", zip_spec.sources)
            # Every detail card logs a contrast-checked corner badge.
            self.assertGreaterEqual(output.count("detail corner badge"), 4)


if __name__ == "__main__":
    unittest.main(verbosity=2)
