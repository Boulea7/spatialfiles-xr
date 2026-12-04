#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CJK-aware line wrapping core (Pillow-free, standard library only).

This module is the dependency-free core extracted from ``tools/make_poster.py``
so the same wrapping rules can be unit-tested under ``python3 -I`` without
Pillow and ported to the Android app (Kotlin) unchanged in spirit.

Rules implemented by :func:`wrap_text`:

1. ASCII/Latin/digit runs (with attached ASCII punctuation such as
   ``Multi-window`` or ``ZH/EN``) stay one atomic ``word`` token.
2. Han runs are greedily matched against :data:`CJK_UNBREAKABLE_WORDS`
   (longest first); a matched word is one atomic ``han`` token. Unknown Han
   runs are split per character, with a preference for even-Han boundaries.
3. Each CJK/full-width punctuation mark is its own ``punct`` token; the
   greedy scan breaks right after a fitting punctuation mark/space.
4. 避头尾 (kinsoku / line-start & line-end prohibition):
   - a closing punctuation mark (``，。、；：？！）】」』》〉…—%`` and the
     ASCII counterparts ``, . ; : ? ! ) ] }`` …) must never start a line;
     when the greedy break would put one at the head of the next line, the
     mark is squeezed onto the previous line (the line may overflow by at
     most that one glyph);
   - an opening bracket (``（【「『《〈`` and ASCII ``( [ {`` …) must never
     end a line; when the greedy break leaves one at the tail of the current
     line, the bracket is pushed to the next line.

The ``measure`` callback maps a candidate rendered line to its width; tests
pass a deterministic counting measurer while ``make_poster.wrap_cjk`` passes
a Pillow font-metric measurer.
"""

from __future__ import annotations

from collections.abc import Callable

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

# 避头：这些字符（闭句读/闭括号等）不允许出现在一行的第一个字符。
# 前半为任务规定的中文标点，后半为对应的英文标点；引号类闭引号一并纳入。
KINSUKU_LINE_START_FORBIDDEN: frozenset[str] = frozenset(
    "，。、；：？！）】」』》〉…—%”’"
    ",.;:!?)]}"
)

# 避尾：这些开括号不允许出现在一行的最后一个字符。
KINSUKU_LINE_END_FORBIDDEN: frozenset[str] = frozenset(
    "（【「『《〈“‘"
    "([{"
)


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


def _first_visible_token(tokens: list[_WrapToken], start: int, end: int) -> int | None:
    """Index of the first non-whitespace token in ``tokens[start:end]``."""
    for j in range(start, end):
        if tokens[j].kind != "sp":
            return j
    return None


def _last_visible_token(tokens: list[_WrapToken], start: int, end: int) -> int | None:
    """Index of the last non-whitespace token in ``tokens[start:end]``."""
    for j in range(end - 1, start - 1, -1):
        if tokens[j].kind != "sp":
            return j
    return None


def apply_kinsoku(
    tokens: list[_WrapToken],
    spans: list[list[int]],
) -> list[list[int]]:
    """Adjust greedy line spans so 避头尾 rules hold at soft wrap boundaries.

    ``spans`` is a list of mutable ``[start, end)`` token ranges, one per
    visual line produced by the greedy scan. Boundaries that sit on a hard
    ``\\n`` token (the previous span ends just before the ``nl`` token and the
    next starts just after it) are left untouched.

    Each soft boundary is settled left-to-right with monotonic moves:

    * if the next line would start with a :data:`KINSUKU_LINE_START_FORBIDDEN`
      single punctuation mark (a CJK ``punct`` token or a one-char ASCII
      punctuation ``word``), the mark is squeezed onto the previous line
      (boundary moves right past it). The squeezed mark is one glyph wide, so
      the previous line can exceed the target width by at most the number of
      consecutive squeezed marks — the standard 「挤标点」 remedy;
    * if the previous line would end with a
      :data:`KINSUKU_LINE_END_FORBIDDEN` opening bracket, that bracket token is
      pushed to the next line (boundary moves left before it; opening brackets
      are allowed at line heads).

    Longer atomic tokens whose first character is a forbidden mark (e.g. an
    ASCII run like ``,foo``) are left alone: ASCII words are never split and
    such runs do not occur as standalone punctuation in Chinese store copy.

    Adjusting boundary ``k`` only changes the tail edge of line ``k`` and the
    head edge of line ``k+1``; the edges checked at neighbouring boundaries
    are untouched, so one left-to-right pass with an inner settle loop is
    enough. The iteration cap is a defensive bound for pathological runs.
    """
    n_tokens = len(tokens)
    for k in range(len(spans) - 1):
        for _ in range(n_tokens + 2):
            s0, e0 = spans[k]
            s1, e1 = spans[k + 1]
            if e0 != s1:
                break  # hard newline boundary (nl token gap): never touch

            # Rule 1: no line may start with a closing punctuation mark.
            head_idx = _first_visible_token(tokens, s1, e1)
            if head_idx is not None and tokens[head_idx].text[:1] in KINSUKU_LINE_START_FORBIDDEN:
                head_tok = tokens[head_idx]
                single_mark = head_tok.kind == "punct" or (
                    len(head_tok.text) == 1 and head_tok.text in KINSUKU_LINE_START_FORBIDDEN
                )
                if not single_mark:
                    # 长原子词（如 ,foo）首字符虽是禁则标点，但 ASCII 词不可拆，
                    # 且中文文案里不会作为独立标点出现：保持原样，避免边界来回移动。
                    break
                # 把标点挤进上一行：boundary moves right past the mark.
                new_boundary = head_idx + 1
                spans[k][1] = new_boundary
                spans[k + 1][0] = new_boundary
                continue

            # Rule 2: no line may end with an opening bracket.
            tail_idx = _last_visible_token(tokens, s0, e0)
            if tail_idx is not None and tokens[tail_idx].text[-1:] in KINSUKU_LINE_END_FORBIDDEN:
                # 把开括号挪到下一行行首（开括号允许出现在行首）。
                spans[k][1] = tail_idx
                spans[k + 1][0] = tail_idx
                continue

            break
    return spans


def wrap_text(
    text: str,
    max_width: int | float,
    measure: Callable[[str], float],
    unbreakable: frozenset[str] | set[str] = CJK_UNBREAKABLE_WORDS,
) -> list[str]:
    """Greedy CJK-aware line wrapping with word protection and 避头尾.

    This is the Pillow-free core of ``make_poster.wrap_cjk``; ``measure`` maps
    a candidate line string to its rendered width (tests pass a simple counting
    measurer). The greedy scan:

    1. ASCII ``word`` tokens are atomic — never break inside a Latin word.
    2. It breaks immediately after a fitting CJK punctuation mark, space or
       interpunct, so Chinese copy prefers those boundaries.
    3. Words in ``unbreakable`` are atomic; for ordinary runs of single Han
       characters the forced break is shifted to an even Han-character
       boundary when possible (the "break every two Han chars" preference),
       which keeps common two-character words together even without a lexicon
       entry.
    4. :func:`apply_kinsoku` then repairs 避头尾 violations at soft boundaries
       (closing punctuation never starts a line; opening brackets never end
       one).
    """
    tokens = tokenize_cjk(text, unbreakable)
    spans: list[list[int]] = []
    start = 0
    i = 0
    n = len(tokens)
    while i < n:
        tok = tokens[i]
        if tok.kind == "nl":
            spans.append([start, i])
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
                spans.append([start, i - 1])
                start = i - 1
                continue

        spans.append([start, i])
        start = i
    spans.append([start, n])

    spans = apply_kinsoku(tokens, spans)
    return [_render_tokens(tokens, s, e) for s, e in spans]
