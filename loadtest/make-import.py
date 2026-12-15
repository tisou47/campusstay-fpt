"""Sinh file danh sách sinh viên giả cho loadtest/run-import.sh (lát 33, đặc tả mục 4.2). Chỉ thư viện chuẩn.

Dùng: python3 - <xlsx|csv> <số đầu> <số lượng> < loadtest/make-import.py > file      hoặc --self-test
Sinh viên thứ n: MSSV LT<n 6 số>, email nhap<n>@loadtest.invalid (tên miền .invalid không bao giờ có thật).
Ba cột Khóa, Ngành, Trạng thái để trống như file mẫu thường dùng: hệ thống tự suy ra từ MSSV.
"""
import io
import sys
import zipfile
from xml.sax.saxutils import escape

HEADER = ["MSSV", "Họ tên", "Email", "Giới tính", "Khóa", "Ngành", "Trạng thái"]
LAST = ["Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Đặng", "Bùi"]
MIDDLE = ["Văn", "Thị", "Minh", "Ngọc", "Đức"]
FIRST = ["An", "Bình", "Cường", "Dũng", "Hà", "Khánh", "Linh", "Phương", "Quỳnh", "Tuấn", "Yến"]
NS = "http://schemas.openxmlformats.org"


def rows(first: int, count: int) -> list[list[str]]:
    return [HEADER] + [[f"LT{n:06d}", f"{LAST[n % 7]} {MIDDLE[n % 5]} {FIRST[n % 11]}", f"nhap{n:06d}@loadtest.invalid",
                        "Nữ" if n % 2 == 0 else "Nam", "", "", ""] for n in range(first, first + count)]


def xlsx(data: list[list[str]]) -> bytes:
    """Chữ nằm trong sharedStrings như file Excel lưu."""
    index: dict[str, int] = {}
    sheet = "".join(
        f'<row r="{r}">' + "".join(f'<c r="{"ABCDEFG"[c]}{r}" t="s"><v>{index.setdefault(v, len(index))}</v></c>'
                                   for c, v in enumerate(row) if v) + "</row>"
        for r, row in enumerate(data, 1))
    parts = {
        "[Content_Types].xml": f'<Types xmlns="{NS}/package/2006/content-types">'
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
            + "".join(f'<Override PartName="/xl/{p}.xml" ContentType="application/vnd.openxmlformats-officedocument.'
                      f'spreadsheetml.{t}+xml"/>' for p, t in (("workbook", "sheet.main"),
                      ("worksheets/sheet1", "worksheet"), ("sharedStrings", "sharedStrings"))) + "</Types>",
        "_rels/.rels": f'<Relationships xmlns="{NS}/package/2006/relationships"><Relationship Id="rId1" '
            f'Type="{NS}/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>',
        "xl/workbook.xml": f'<workbook xmlns="{NS}/spreadsheetml/2006/main" xmlns:r="{NS}/officeDocument/2006/relationships">'
            '<sheets><sheet name="Sinh viên" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": f'<Relationships xmlns="{NS}/package/2006/relationships">'
            + "".join(f'<Relationship Id="rId{i}" Type="{NS}/officeDocument/2006/relationships/{t}" Target="{p}.xml"/>'
                      for i, t, p in ((1, "worksheet", "worksheets/sheet1"), (2, "sharedStrings", "sharedStrings")))
            + "</Relationships>",
        "xl/worksheets/sheet1.xml": f'<worksheet xmlns="{NS}/spreadsheetml/2006/main"><sheetData>{sheet}</sheetData></worksheet>',
        "xl/sharedStrings.xml": f'<sst xmlns="{NS}/spreadsheetml/2006/main">'
            + "".join(f"<si><t>{escape(v)}</t></si>" for v in index) + "</sst>",
    }
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, body in parts.items():
            z.writestr(name, '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n' + body)
    return out.getvalue()


def csv(data: list[list[str]]) -> bytes:
    return ("﻿" + "".join(",".join(row) + "\r\n" for row in data)).encode("utf-8")


def self_test() -> None:
    data = rows(900001, 5000)
    assert len({r[0] for r in data}) == len({r[2] for r in data}) == 5001
    with zipfile.ZipFile(io.BytesIO(xlsx(data))) as z:
        assert z.read("xl/worksheets/sheet1.xml").count(b"<row ") == 5001
    assert csv(data).count(b"\r\n") == 5001 and max(len(xlsx(data)), len(csv(data))) < 5 * 1024 * 1024
    print("OK")


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        self_test()
    else:
        kind, first, count = sys.argv[1:]
        sys.stdout.buffer.write({"xlsx": xlsx, "csv": csv}[kind](rows(int(first), int(count))))
