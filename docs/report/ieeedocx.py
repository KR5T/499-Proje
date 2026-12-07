"""Minimal IEEE-conference-style .docx writer using only the Python standard library.

Layout follows the IEEE conference template: US Letter, Times New Roman, title and authors in one
column, body in two columns, 10 pt justified text, Roman-numeral small-caps section headings,
table captions above tables, figure captions below figures, 8 pt references.
"""
import re
import zipfile
from xml.sax.saxutils import escape

TWIP = 1440            # per inch
EMU = 914400           # per inch

def _x(s):
    return escape(s, {'"': "&quot;"})


class Doc:
    def __init__(self):
        self.body = []
        self.media = []          # (name, bytes)
        self.fig_no = 0
        self.tab_no = 0

    # ---------- inline markup: **bold**, *italic*, `code` ----------
    def runs(self, text, size=None, bold=False, italic=False, smallcaps=False, font=None):
        out = []
        for tok in re.split(r'(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`)', text):
            if not tok:
                continue
            b, i, f, t = bold, italic, font, tok
            if tok.startswith('**'):
                b, t = True, tok[2:-2]
            elif tok.startswith('*'):
                i, t = True, tok[1:-1]
            elif tok.startswith('`'):
                f, t = 'Courier New', tok[1:-1]
            out.append(self.run(t, size, b, i, smallcaps, f, code=tok.startswith('`')))
        return ''.join(out)

    def run(self, t, size=None, bold=False, italic=False, smallcaps=False, font=None, code=False):
        rpr = []
        if font:
            rpr.append(f'<w:rFonts w:ascii="{font}" w:hAnsi="{font}" w:cs="{font}"/>')
        if bold:
            rpr.append('<w:b/>')
        if italic:
            rpr.append('<w:i/>')
        if smallcaps:
            rpr.append('<w:smallCaps/>')
        if size or code:
            sz = int((size or 10) * 2) - (2 if code else 0)
            rpr.append(f'<w:sz w:val="{sz}"/><w:szCs w:val="{sz}"/>')
        return f'<w:r><w:rPr>{"".join(rpr)}</w:rPr><w:t xml:space="preserve">{_x(t)}</w:t></w:r>'

    def p(self, inner, align='both', indent=True, before=0, after=0, keep=False, line=None):
        ppr = []                                          # OOXML order: keepNext, spacing, ind, jc
        if keep:
            ppr.append('<w:keepNext/>')
        ppr.append(f'<w:spacing w:before="{before}" w:after="{after}"'
                   + (f' w:line="{line}" w:lineRule="auto"' if line else '') + '/>')
        if indent:
            ppr.append('<w:ind w:firstLine="202"/>')     # 3.6 mm, as in the IEEE template
        ppr.append(f'<w:jc w:val="{align}"/>')
        self.body.append(f'<w:p><w:pPr>{"".join(ppr)}</w:pPr>{inner}</w:p>')

    # ---------- blocks ----------
    def title(self, text):
        self.p(self.run(text, size=24), align='center', indent=False, after=240)

    def authors(self, people, affiliation):
        """people: list of (name, id). Rendered as a centered block (IEEE allows a compact author list)."""
        names = ', '.join(n for n, _ in people)
        self.p(self.run(names, size=11), align='center', indent=False, after=60)
        ids = ' · '.join(f'{n.split()[0]} {n.split()[-1]}: {i}' for n, i in people)
        self.p(self.run(ids, size=9, italic=True), align='center', indent=False, after=60)
        self.p(self.run(affiliation, size=10), align='center', indent=False, after=240)

    def two_columns(self):
        """Ends the single-column title section; everything after it is in two columns."""
        self.body.append(
            '<w:p><w:pPr><w:sectPr>'
            f'<w:pgSz w:w="{int(8.5*TWIP)}" w:h="{11*TWIP}"/>'
            '<w:pgMar w:top="1080" w:right="900" w:bottom="1440" w:left="900" w:header="720" w:footer="720" w:gutter="0"/>'
            '<w:cols w:space="720"/>'
            '</w:sectPr></w:pPr></w:p>')

    def _sect(self, cols):
        c = '<w:cols w:num="2" w:space="245"/>' if cols == 2 else '<w:cols w:space="720"/>'
        self.body.append(
            '<w:p><w:pPr><w:sectPr><w:type w:val="continuous"/>'
            f'<w:pgSz w:w="{int(8.5*TWIP)}" w:h="{11*TWIP}"/>'
            '<w:pgMar w:top="1080" w:right="900" w:bottom="1440" w:left="900" w:header="720" w:footer="720" w:gutter="0"/>'
            f'{c}</w:sectPr></w:pPr></w:p>')

    def begin_wide(self):
        """Ends the current two-column section; what follows spans the full page width (IEEE 'figure*')."""
        self._sect(2)

    def end_wide(self):
        """Ends the full-width block; text continues in two columns."""
        self._sect(1)

    def abstract(self, text):
        self.p(self.run('Abstract', size=9, bold=True, italic=True) + self.run('—', size=9, bold=True)
               + self.runs(text, size=9, bold=True), after=120)

    def index_terms(self, text):
        self.p(self.run('Index Terms', size=9, bold=True, italic=True) + self.run('—', size=9, bold=True)
               + self.runs(text, size=9, bold=True), after=120)

    def h1(self, numeral, text):
        self.p(self.run(f'{numeral}. ', size=10) + self.run(text, size=10, smallcaps=True),
               align='center', indent=False, before=160, after=80, keep=True)

    def h2(self, letter, text):
        self.p(self.run(f'{letter}. ', size=10, italic=True) + self.run(text, size=10, italic=True),
               align='left', indent=False, before=80, after=40, keep=True)

    def para(self, text):
        self.p(self.runs(text, size=10))

    def bullets(self, items):
        for it in items:
            self.body.append(
                '<w:p><w:pPr><w:spacing w:before="0" w:after="0"/>'
                '<w:ind w:left="288" w:hanging="144"/><w:jc w:val="both"/></w:pPr>'
                + self.run('• ', size=10) + self.runs(it, size=10) + '</w:p>')

    def code(self, lines):
        for i, ln in enumerate(lines):
            self.body.append(
                f'<w:p><w:pPr>{"<w:keepNext/>" if i < len(lines) - 1 else ""}'
                '<w:spacing w:before="0" w:after="0" w:line="200" w:lineRule="exact"/>'
                '<w:ind w:left="72"/><w:jc w:val="left"/></w:pPr>'
                + self.run(ln, size=7.5, font='Courier New') + '</w:p>')
        self.p('', after=60, indent=False)

    def table(self, caption, header, rows, widths=None, size=8):
        """IEEE: 'TABLE I' + caption above the table, small caps, centered."""
        self.tab_no += 1
        roman = _roman(self.tab_no)
        self.p(self.run(f'TABLE {roman}', size=8), align='center', indent=False, before=120, keep=True)
        self.p(self.run(caption, size=8, smallcaps=True), align='center', indent=False, after=60, keep=True)
        ncol = len(header)
        total = int(3.4 * TWIP)                         # one column ≈ 3.4 in
        widths = widths or [1] * ncol
        ws = [int(total * w / sum(widths)) for w in widths]
        grid = ''.join(f'<w:gridCol w:w="{w}"/>' for w in ws)

        def cell(text, w, bold=False):
            return (f'<w:tc><w:tcPr><w:tcW w:w="{w}" w:type="dxa"/></w:tcPr>'
                    '<w:p><w:pPr><w:spacing w:before="10" w:after="10"/><w:jc w:val="center"/></w:pPr>'
                    + self.runs(str(text), size=size, bold=bold) + '</w:p></w:tc>')
        trs = ['<w:tr><w:trPr><w:tblHeader/></w:trPr>' + ''.join(cell(h, w, True) for h, w in zip(header, ws)) + '</w:tr>']
        for r in rows:
            trs.append('<w:tr><w:trPr><w:cantSplit/></w:trPr>' + ''.join(cell(c, w) for c, w in zip(r, ws)) + '</w:tr>')
        borders = ''.join(f'<w:{b} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                          for b in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))
        self.body.append(
            f'<w:tbl><w:tblPr><w:tblW w:w="{total}" w:type="dxa"/><w:jc w:val="center"/>'
            f'<w:tblBorders>{borders}</w:tblBorders>'
            '<w:tblLayout w:type="fixed"/><w:tblCellMar><w:left w:w="40" w:type="dxa"/><w:right w:w="40" w:type="dxa"/></w:tblCellMar>'
            f'</w:tblPr><w:tblGrid>{grid}</w:tblGrid>{"".join(trs)}</w:tbl>')
        self.p('', after=80, indent=False)
        return roman

    def figure(self, png_bytes, px_w, px_h, caption, width_in=3.3):
        self.fig_no += 1
        n = self.fig_no
        name = f'image{n}.png'
        self.media.append((name, png_bytes))
        rid = f'rIdImg{n}'
        cx = int(width_in * EMU)
        cy = int(cx * px_h / px_w)
        drawing = (
            f'<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">'
            f'<wp:extent cx="{cx}" cy="{cy}"/><wp:docPr id="{n}" name="Figure {n}"/>'
            '<a:graphic xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">'
            '<a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">'
            '<pic:pic xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">'
            f'<pic:nvPicPr><pic:cNvPr id="{n}" name="{name}"/><pic:cNvPicPr/></pic:nvPicPr>'
            f'<pic:blipFill><a:blip r:embed="{rid}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>'
            f'<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
            '<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>'
            '</a:graphicData></a:graphic></wp:inline></w:drawing></w:r>')
        self.p(drawing, align='center', indent=False, before=120, keep=True)
        self.p(self.run(f'Fig. {n}. ', size=8) + self.runs(caption, size=8), align='both', indent=False, after=120)
        return n

    def references(self, refs):
        for i, r in enumerate(refs, 1):
            self.body.append(
                '<w:p><w:pPr><w:spacing w:before="0" w:after="20"/>'
                '<w:ind w:left="360" w:hanging="360"/><w:jc w:val="both"/></w:pPr>'
                + self.run(f'[{i}]\t', size=8) + self.runs(r, size=8) + '</w:p>')

    # ---------- package ----------
    def save(self, path, title, author):
        final_sect = (
            '<w:sectPr><w:type w:val="continuous"/>'
            f'<w:pgSz w:w="{int(8.5*TWIP)}" w:h="{11*TWIP}"/>'
            '<w:pgMar w:top="1080" w:right="900" w:bottom="1440" w:left="900" w:header="720" w:footer="720" w:gutter="0"/>'
            '<w:cols w:num="2" w:space="245"/></w:sectPr>')
        document = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" '
            'xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" '
            'xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing">'
            f'<w:body>{"".join(self.body)}{final_sect}</w:body></w:document>')
        styles = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
            '<w:docDefaults><w:rPrDefault><w:rPr>'
            '<w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman" w:eastAsia="Times New Roman"/>'
            '<w:sz w:val="20"/><w:szCs w:val="20"/><w:lang w:val="en-US"/></w:rPr></w:rPrDefault>'
            '<w:pPrDefault><w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr></w:pPrDefault>'
            '</w:docDefaults>'
            '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>'
            '</w:styles>')
        settings = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
            '<w:defaultTabStop w:val="360"/><w:compat><w:compatSetting w:name="compatibilityMode" '
            'w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>')
        rels = ['<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>',
                '<Relationship Id="rIdSettings" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>']
        for i, (name, _) in enumerate(self.media, 1):
            rels.append(f'<Relationship Id="rIdImg{i}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/{name}"/>')
        doc_rels = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
                    '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                    + ''.join(rels) + '</Relationships>')
        content_types = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
            '<Default Extension="xml" ContentType="application/xml"/>'
            '<Default Extension="png" ContentType="image/png"/>'
            '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>'
            '<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>'
            '<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>'
            '<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>'
            '</Types>')
        root_rels = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>'
            '<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>'
            '</Relationships>')
        core = (
            '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
            '<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" '
            'xmlns:dc="http://purl.org/dc/elements/1.1/">'
            f'<dc:title>{_x(title)}</dc:title><dc:creator>{_x(author)}</dc:creator></cp:coreProperties>')
        with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('[Content_Types].xml', content_types)
            z.writestr('_rels/.rels', root_rels)
            z.writestr('docProps/core.xml', core)
            z.writestr('word/document.xml', document)
            z.writestr('word/styles.xml', styles)
            z.writestr('word/settings.xml', settings)
            z.writestr('word/_rels/document.xml.rels', doc_rels)
            for name, data in self.media:
                z.writestr(f'word/media/{name}', data)


def _roman(n):
    vals = [(10, 'X'), (9, 'IX'), (5, 'V'), (4, 'IV'), (1, 'I')]
    out = ''
    for v, s in vals:
        while n >= v:
            out += s
            n -= v
    return out
