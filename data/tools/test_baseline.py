import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from normalize import normalize, parse_fare_vnd, parse_headway, parse_hours, search_key, write_assets
from validate import validate, write_report


class BaselineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = normalize()

    def test_fares_and_operating_fields(self):
        self.assertEqual(parse_fare_vnd("15,000 VNĐ"), 15000)
        self.assertIsNone(parse_fare_vnd(""))
        self.assertIsNone(parse_fare_vnd("0 VNĐ"))
        self.assertEqual(parse_headway("12 - 18"), [12, 18])
        self.assertEqual(parse_headway("60"), [60, 60])
        self.assertIsNone(parse_headway(""))
        self.assertIsNone(parse_headway("0 - 105"))
        self.assertEqual(parse_hours("05:15 - 19:30"), {"startMinutes": 315, "endMinutes": 1170})
        self.assertIsNone(parse_hours("24:00 - 25:00"))
        self.assertIsNone(parse_hours("4:00 - 22:00"))

    def test_search_key(self):
        self.assertEqual(search_key("  Chợ  Thủ Đức "), "cho thu duc")

    def test_excludes_special_incomplete_and_gap_routes(self):
        kept_route_nos = {row["routeNo"] for row in self.data[2]}
        self.assertEqual(len(kept_route_nos), 118)
        excluded = {"08", "36", "60-3", "62-4", "62-5", "70-3", "90", "DL01", "DL02", "Water Bus 01", "Tuyến Phà 01"}
        self.assertTrue(kept_route_nos.isdisjoint(excluded))
        self.assertIn("D4", kept_route_nos)
        for direction in self.data[1]:
            self.assertEqual(direction["segments"][0]["pathPoints"], "")
            for segment in direction["segments"][1:]:
                self.assertGreaterEqual(len(segment["pathPoints"].split()), 2)

    def test_reproducibility_and_invalid_exit_code(self):
        with tempfile.TemporaryDirectory() as temp:
            first, second = Path(temp) / "first", Path(temp) / "second"
            write_assets(first, self.data)
            write_assets(second, normalize())
            for file in first.iterdir():
                self.assertEqual(file.read_bytes(), (second / file.name).read_bytes(), file.name)
            validate(first)

            # Regenerate the manifest so the invalid reference reaches structural validation.
            invalid = normalize()
            invalid[1][0]["stopIds"][0] = -1
            write_assets(first, invalid)
            result = subprocess.run(
                [sys.executable, "-B", str(Path(__file__).with_name("validate.py")), "--assets", str(first)],
                capture_output=True, text=True,
            )
            self.assertEqual(result.returncode, 1)
            self.assertIn("Unknown stop", result.stderr)

    def test_rejects_missing_shape_or_orphan_stop(self):
        data = normalize()
        data[1][0]["segments"][1]["pathPoints"] = ""
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            write_assets(directory, data)
            with self.assertRaisesRegex(ValueError, "Missing pathPoints"):
                validate(directory)

    def test_write_report_lists_118_complete_routes(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp) / "assets"
            report_path = Path(temp) / "data-report.md"
            write_assets(directory, self.data)
            result = validate(directory)
            write_report(report_path, *result)
            text = report_path.read_text(encoding="utf-8")
            self.assertIn("Bộ dữ liệu nền đã lọc sạch", text)
            self.assertIn("không theo dõi xe thời gian thực", text)
            self.assertIn("ước tính", text)
            table_rows = [line for line in text.splitlines() if line.startswith("| ") and not line.startswith("| RouteNo |")]
            self.assertEqual(len(table_rows), 118)
