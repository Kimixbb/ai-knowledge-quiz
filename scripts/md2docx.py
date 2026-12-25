#!/usr/bin/env python3
"""Convert the project's Markdown design docs to a styled Word document.

Usage: python md2docx.py input.md output.docx
Supports the subset of Markdown used by docs/06-09: headings, paragraphs,
bullet/numbered lists, blockquotes, fenced code blocks, pipe tables, inline
code, bold text and links.
"""
import re
import sys

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

BODY_FONT = "宋体"
HEAD_FONT = "微软雅黑"
CODE_FONT = "Consolas"
INK = RGBColor(0x22, 0x2B, 0x3A)
HEAD_COLOR = RGBColor(0x1F, 0x3A, 0x68)
ACCENT = RGBColor(0x2F, 0x54, 0x96)


def set_east_asia(run, font_name):
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:eastAsia"), font_name)
    rfonts.set(qn("w:ascii"), font_name)
    rfonts.set(qn("w:hAnsi"), font_name)


def style_run(run, *, size=10.5, bold=False, italic=False, code=False,
              color=INK, font=None):
    name = font or (CODE_FONT if code else BODY_FONT)
    run.font.name = name
    run.font.size = Pt(size)
    run.bold = bold or None
    run.italic = italic or None
    run.font.color.rgb = color
    set_east_asia(run, name)
    return run


def shade_paragraph(paragraph, fill):
    ppr = paragraph._p.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    ppr.append(shd)


def shade_cell(cell, fill):
    tcpr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    tcpr.append(shd)


def set_cell_margins(cell, top=60, bottom=60, left=80, right=80):
    tcpr = cell._tc.get_or_add_tcPr()
    mar = OxmlElement("w:tcMar")
    for side, value in (("top", top), ("left", left), ("bottom", bottom), ("right", right)):
        node = OxmlElement(f"w:{side}")
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")
        mar.append(node)
    tcpr.append(mar)


def mark_header_row(row):
    trpr = row._tr.get_or_add_trPr()
    header = OxmlElement("w:tblHeader")
    header.set(qn("w:val"), "true")
    trpr.append(header)


def add_page_field(paragraph):
    run = paragraph.add_run()
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = " PAGE "
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    run._r.append(begin)
    run._r.append(instr)
    run._r.append(end)
    style_run(run, size=8.5, color=RGBColor(0x70, 0x7B, 0x8C))


def split_table_row(line):
    """Split a pipe table row, keeping pipes inside inline code intact."""
    text = line.strip()
    if text.startswith("|"):
        text = text[1:]
    if text.endswith("|"):
        text = text[:-1]
    cells, buf, in_code, escaped = [], [], False, False
    for ch in text:
        if escaped:
            buf.append(ch)
            escaped = False
            continue
        if ch == "\\":
            escaped = True
            continue
        if ch == "`":
            in_code = not in_code
            buf.append(ch)
            continue
        if ch == "|" and not in_code:
            cells.append("".join(buf).strip())
            buf = []
        else:
            buf.append(ch)
    cells.append("".join(buf).strip())
    return cells


def is_separator_row(cells):
    return bool(cells) and all(re.fullmatch(r":?-{2,}:?", c.strip()) for c in cells)


def add_inline(paragraph, text, *, size=10.5, base_bold=False, color=INK, font=None):
    """Render inline markdown (bold, inline code, links)."""
    pattern = re.compile(r"(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))")
    pos = 0
    for match in pattern.finditer(text):
        if match.start() > pos:
            style_run(paragraph.add_run(text[pos:match.start()]), size=size, bold=base_bold,
                      color=color, font=font)
        token = match.group(0)
        if token.startswith("**") and token.endswith("**"):
            style_run(paragraph.add_run(token[2:-2]), size=size, bold=True, color=color, font=font)
        elif token.startswith("`") and token.endswith("`"):
            style_run(paragraph.add_run(token[1:-1]), size=size - 1, code=True,
                      color=RGBColor(0x7A, 0x2E, 0x2E), bold=base_bold)
        else:
            label = token[1:token.index("](")]
            style_run(paragraph.add_run(label), size=size, bold=base_bold,
                      color=ACCENT, font=font)
        pos = match.end()
    if pos < len(text):
        style_run(paragraph.add_run(text[pos:]), size=size, bold=base_bold, color=color, font=font)


def add_code_block(doc, lines):
    p = doc.add_paragraph()
    p.paragraph_format.left_indent = Cm(0.25)
    p.paragraph_format.right_indent = Cm(0.25)
    p.paragraph_format.space_before = Pt(3)
    p.paragraph_format.space_after = Pt(5)
    p.paragraph_format.line_spacing = 1.0
    shade_paragraph(p, "F4F6FA")
    for i, line in enumerate(lines):
        if i:
            p.add_run().add_break()
        run = p.add_run(line if line else " ")
        style_run(run, size=8.2, code=True, color=RGBColor(0x33, 0x3A, 0x48))
    return p


def add_table(doc, rows):
    if not rows:
        return
    header = split_table_row(rows[0])
    body_rows = [split_table_row(r) for r in rows[1:] if r.strip().startswith("|")]
    if body_rows and is_separator_row(body_rows[0]):
        body_rows = body_rows[1:]
    cols = len(header)
    table = doc.add_table(rows=1, cols=cols)
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = True
    hdr = table.rows[0]
    mark_header_row(hdr)
    for idx, value in enumerate(header[:cols]):
        cell = hdr.cells[idx]
        shade_cell(cell, "DCE6F2")
        set_cell_margins(cell)
        p = cell.paragraphs[0]
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        add_inline(p, value, size=8.2, base_bold=True, color=HEAD_COLOR)
    for row in body_rows:
        cells = table.add_row().cells
        for idx in range(cols):
            value = row[idx] if idx < len(row) else ""
            cell = cells[idx]
            set_cell_margins(cell)
            p = cell.paragraphs[0]
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.05
            add_inline(p, value.replace("<br>", " "), size=7.8)
    # small gap after table
    gap = doc.add_paragraph()
    gap.paragraph_format.space_after = Pt(2)
    gap.paragraph_format.space_before = Pt(0)
    gap.paragraph_format.line_spacing = 1.0


def add_heading(doc, level, text):
    if level == 1:
        p = doc.add_paragraph(style="Title")
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        run = p.add_run(text)
        style_run(run, size=24, bold=True, color=HEAD_COLOR, font=HEAD_FONT)
        p.paragraph_format.space_before = Pt(6)
        p.paragraph_format.space_after = Pt(14)
        return
    style = f"Heading {min(level - 1, 4)}"
    p = doc.add_paragraph(style=style)
    sizes = {2: 15, 3: 12.5, 4: 11.5, 5: 10.5}
    run = p.add_run(text)
    style_run(run, size=sizes.get(level, 10.5), bold=True, color=HEAD_COLOR, font=HEAD_FONT)
    p.paragraph_format.space_before = Pt(12 if level == 2 else 8)
    p.paragraph_format.space_after = Pt(5)
    return p


def setup_document(title):
    doc = Document()
    section = doc.sections[0]
    section.page_height = Cm(29.7)
    section.page_width = Cm(21.0)
    section.top_margin = Cm(2.0)
    section.bottom_margin = Cm(1.8)
    section.left_margin = Cm(2.0)
    section.right_margin = Cm(1.8)
    normal = doc.styles["Normal"]
    normal.font.name = BODY_FONT
    normal.font.size = Pt(10.5)
    normal.font.color.rgb = INK
    normal._element.rPr.rFonts.set(qn("w:eastAsia"), BODY_FONT)
    normal.paragraph_format.line_spacing = 1.25
    normal.paragraph_format.space_after = Pt(4)
    # header
    hp = section.header.paragraphs[0]
    hp.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    style_run(hp.add_run("驾轻 · 驾考刷题助手"), size=8.5, color=RGBColor(0x70, 0x7B, 0x8C))
    # footer with page field
    fp = section.footer.paragraphs[0]
    fp.alignment = WD_ALIGN_PARAGRAPH.CENTER
    style_run(fp.add_run("第 "), size=8.5, color=RGBColor(0x70, 0x7B, 0x8C))
    add_page_field(fp)
    style_run(fp.add_run(" 页"), size=8.5, color=RGBColor(0x70, 0x7B, 0x8C))
    doc.core_properties.title = title
    doc.core_properties.author = "B"
    doc.core_properties.subject = "驾轻 · 驾考刷题助手"
    return doc


def convert(input_path, output_path):
    text = open(input_path, "r", encoding="utf-8").read().replace("\r\n", "\n")
    lines = text.split("\n")
    title = next((m.group(2).strip() for m in
                  (re.match(r"^(#{1,6})\s+(.*)$", l) for l in lines) if m and m.group(1) == "#"),
                 "文档")
    doc = setup_document(title)
    buffer = []
    i = 0

    def flush_paragraph():
        if not buffer:
            return
        joined = " ".join(s.strip() for s in buffer).strip()
        buffer.clear()
        if not joined:
            return
        p = doc.add_paragraph()
        add_inline(p, joined)

    while i < len(lines):
        line = lines[i]
        stripped = line.strip()

        if stripped.startswith("```"):
            flush_paragraph()
            i += 1
            code = []
            while i < len(lines) and not lines[i].strip().startswith("```"):
                code.append(lines[i])
                i += 1
            i += 1  # closing fence
            add_code_block(doc, code)
            continue

        if stripped.startswith("|") and stripped.endswith("|"):
            flush_paragraph()
            rows = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                rows.append(lines[i].strip())
                i += 1
            add_table(doc, rows)
            continue

        heading = re.match(r"^(#{1,6})\s+(.*)$", stripped)
        if heading:
            flush_paragraph()
            add_heading(doc, len(heading.group(1)), heading.group(2).strip())
            i += 1
            continue

        if not stripped:
            flush_paragraph()
            i += 1
            continue

        if re.fullmatch(r"-{3,}|\*{3,}|_{3,}", stripped):
            flush_paragraph()
            i += 1
            continue

        bullet = re.match(r"^(\s*)[-*+]\s+(.*)$", line)
        if bullet:
            flush_paragraph()
            p = doc.add_paragraph(style="List Bullet")
            p.paragraph_format.space_after = Pt(2)
            add_inline(p, bullet.group(2).strip())
            i += 1
            continue

        numbered = re.match(r"^(\s*)\d+[.)]\s+(.*)$", line)
        if numbered:
            flush_paragraph()
            p = doc.add_paragraph(style="List Number")
            p.paragraph_format.space_after = Pt(2)
            add_inline(p, numbered.group(2).strip())
            i += 1
            continue

        if stripped.startswith(">"):
            flush_paragraph()
            p = doc.add_paragraph()
            p.paragraph_format.left_indent = Cm(0.5)
            p.paragraph_format.right_indent = Cm(0.4)
            p.paragraph_format.space_before = Pt(3)
            p.paragraph_format.space_after = Pt(5)
            shade_paragraph(p, "F7F9FC")
            q = stripped.lstrip(">").strip()
            add_inline(p, q, size=9.8, color=RGBColor(0x4A, 0x55, 0x66))
            i += 1
            continue

        buffer.append(line)
        i += 1

    flush_paragraph()
    doc.save(output_path)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print("usage: md2docx.py input.md output.docx")
        sys.exit(2)
    convert(sys.argv[1], sys.argv[2])
    print(f"converted {sys.argv[1]} -> {sys.argv[2]}")
