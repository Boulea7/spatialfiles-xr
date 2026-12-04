#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
test_cjk_wrap.py — tools/cjk_wrap.py 的避头尾（kinsoku）断行测试。

cjk_wrap 是从 make_poster.py 抽出的纯标准库断行核心，因此本模块在
系统 ``python3 -I``（无 Pillow）下也会真实执行：

    python3 -I -m unittest discover -s tools
"""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS_DIR))

import cjk_wrap as cw  # noqa: E402


# 确定性度量器：汉字/全角标点宽 10，ASCII 宽 6，空格宽 4（与
# test_make_poster.counting_measure 同口径，但本模块不依赖 Pillow）。
def counting_measure(text: str) -> float:
    width = 0.0
    for ch in text:
        if cw.is_han_char(ch) or cw.is_cjk_punct_char(ch):
            width += 10
        elif ch == " ":
            width += 4
        else:
            width += 6
    return width


def wrap(text: str, width: int, **kwargs) -> list[str]:
    return cw.wrap_text(text, width, counting_measure, **kwargs)


class KinsokuLineStartTests(unittest.TestCase):
    """行首禁则：闭标点不得出现在一行开头。"""

    def test_semicolon_exact_break_never_starts_line_with_semicolon(self) -> None:
        # 任务规定的回归用例：宽度让「高频自动」(40) 恰好放下，再加「；」(10)
        # 就溢出——旧贪心在分号前断行，产出以「；」开头的行。避头尾修复后
        # 分号被挤进上一行，任何行都不得以「；」开头。
        lines = wrap("高频自动；低频手动", 45)
        self.assertEqual(lines[0], "高频自动；")
        self.assertFalse(
            any(line.startswith("；") for line in lines),
            msg=f"出现以「；」开头的行：{lines!r}",
        )
        # 字符不丢失、不重排（无空格文本，拼接应等于原文）。
        self.assertEqual("".join(lines), "高频自动；低频手动")
        # 挤进上一行只超出宽度一个标点字形以内（50 <= 45 + 10）。
        self.assertLessEqual(counting_measure(lines[0]), 45 + 10)

    def test_all_task_listed_line_start_forbidden_chars(self) -> None:
        # 任务点名的全部行首禁则字符：构造「四个汉字 + 禁则标点 + 四个汉字」，
        # width=45 使四个汉字(40) 放下而加上标点即溢出，贪心恰好把断点落在
        # 标点之前；修复后不得有任何行以该标点开头。
        cjk_marks = "，。、；：？！）】」』》〉…—%"
        ascii_marks = ",.;:!?)]}"
        for mark in cjk_marks + ascii_marks:
            with self.subTest(mark=mark):
                text = f"甲乙丙丁{mark}戊己庚辛"
                lines = wrap(text, 45)
                self.assertFalse(
                    any(line.startswith(mark) for line in lines),
                    msg=f"标点 {mark!r} 出现在行首：{lines!r}",
                )
                self.assertEqual("".join(lines), text)

    def test_ascii_semicolon_standalone_token(self) -> None:
        # 半角分号在计数度量下宽 6：「甲乙丙丁;」=46 > 45，断点落在分号前。
        lines = wrap("甲乙丙丁;戊己庚辛", 45)
        self.assertFalse(any(line.startswith(";") for line in lines), msg=lines)
        self.assertTrue(lines[0].endswith(";"))

    def test_consecutive_closing_marks_all_squeezed(self) -> None:
        # 连续两个闭标点时，级联挤压后第二个也不得落到行首。
        lines = wrap("高频自动；。低频内容", 45)
        self.assertFalse(
            any(line[:1] in cw.KINSUKU_LINE_START_FORBIDDEN for line in lines),
            msg=lines,
        )
        self.assertEqual("".join(lines), "高频自动；。低频内容")


class KinsokuLineEndTests(unittest.TestCase):
    """行尾禁则：开括号不得出现在一行末尾。"""

    def test_opening_bracket_at_line_end_is_pushed_down(self) -> None:
        # width=50：「这是一个（」=50 恰好放下，再加「括」溢出，旧结果第一行
        # 以「（」结尾；修复把开括号挪到下一行行首。
        lines = wrap("这是一个（括号开头）的例子内容", 50)
        self.assertFalse(lines[0].endswith("（"), msg=f"行尾出现开括号：{lines!r}")
        self.assertTrue(lines[1].startswith("（"), msg=lines)
        self.assertEqual("".join(lines), "这是一个（括号开头）的例子内容")

    def test_all_task_listed_line_end_forbidden_brackets(self) -> None:
        for mark in "（【「『《〈([{":
            with self.subTest(mark=mark):
                text = f"甲乙丙丁{mark}戊己庚辛"
                lines = wrap(text, 50)
                self.assertFalse(
                    any(line.endswith(mark) for line in lines[:-1]),
                    msg=f"开括号 {mark!r} 出现在行尾：{lines!r}",
                )
                self.assertEqual("".join(lines), text)
                # 被下移的开括号应位于某行行首（开括号允许行首）。
                self.assertTrue(any(line.startswith(mark) for line in lines), msg=lines)


class KinsokuGlobalInvariantTests(unittest.TestCase):
    """对模板真实文案与多种宽度，所有软换行边界都满足避头尾。"""

    SUBTITLE = (
        "最小高质量 PICO Spatial Compose 模板：主窗口 + 独立第二窗口多窗协同，"
        "中英双语、减少透明度、60dp 热区与 R1001 图标管线。"
    )

    def test_template_subtitle_kinsoku_at_various_widths(self) -> None:
        for width in (120, 200, 260, 320, 500, 1020):
            with self.subTest(width=width):
                lines = wrap(self.SUBTITLE, width)
                for idx, line in enumerate(lines):
                    self.assertFalse(
                        line[:1] in cw.KINSUKU_LINE_START_FORBIDDEN,
                        msg=f"width={width} line {idx} starts with forbidden char: {lines!r}",
                    )
                    if idx < len(lines) - 1:
                        self.assertFalse(
                            line[-1:] in cw.KINSUKU_LINE_END_FORBIDDEN,
                            msg=f"width={width} line {idx} ends with opening bracket: {lines!r}",
                        )
                self.assertEqual("".join(line.replace(" ", "") for line in lines),
                                 self.SUBTITLE.replace(" ", ""))

    def test_hard_newline_boundaries_are_preserved(self) -> None:
        # 显式 \n 是硬换行，必须原样保留两行（不在硬边界上做避头尾移位）。
        lines = wrap("第一行内容\n第二行内容", 1000)
        self.assertEqual(lines, ["第一行内容", "第二行内容"])

    def test_existing_greedy_break_after_comma_unchanged(self) -> None:
        # 既有规则：宽度恰好容纳「高频自动，」(50) 时断点仍在逗号之后。
        lines = wrap("高频自动，低频手动", 50)
        self.assertEqual(lines[0], "高频自动，")
        self.assertEqual(lines[1], "低频手动")

    def test_protected_words_still_atomic_with_kinsoku(self) -> None:
        lines = wrap("高频自动协同：自动同步的多窗口模板，避免把高频词拆开。", 220)
        for word in ("高频", "自动", "协同", "同步", "多窗", "模板"):
            self.assertTrue(any(word in line for line in lines),
                            msg=f"protected word {word!r} missing: {lines!r}")
        for line in lines:
            self.assertFalse(line[:1] in cw.KINSUKU_LINE_START_FORBIDDEN, msg=lines)


if __name__ == "__main__":
    unittest.main(verbosity=2)
