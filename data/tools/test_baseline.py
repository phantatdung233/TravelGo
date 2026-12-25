import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from normalize import normalize, parse_fare, parse_headway, parse_hours, search_key, write_assets
from validate import validate, write_report


class BaselineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data = normalize()

    def test_fares(self):
        self.assertEqual(parse_fare("15,000 VNĐ", 24)["amountVnd"], 15000)
        self.assertEqual(parse_fare("330000 VND", 336),
                         {"status": "fareConflict", "amountVnd": 330000, "rawText": "330000 VND"})
        self.assertEqual(parse_fare("", 371), {"status": "fareMissing"})

    def test_operating_fields(self):
        self.assertEqual(parse_headway("12 - 18"), [12, 18])
        self.assertEqual(parse_headway("60"), [60, 60])
        self.assertIsNone(parse_headway(""))
        self.assertEqual(parse_hours("05:15 - 19:30"), {"startMinutes": 315, "endMinutes": 1170})
        self.assertEqual(parse_hours("24:00 - 25:00"), {"rawText": "24:00 - 25:00"})

    def test_search_key(self):
        self.assertEqual(search_key("  Chợ  Thủ Đức "), "cho thu duc")

    def test_gap_fills(self):
        inferred = {}
        for row in self.data[1]:
            for order, stop_id, segment in zip(row["stationOrders"], row["stopIds"], row["segments"], strict=True):
                if segment["synthesized"]:
                    inferred[row["id"]] = (order, stop_id, segment["synthesizedFrom"])
        self.assertEqual(inferred, {
            "R8:0": (13, 535, {"direction": 1, "stationOrder": 56}),
            "R57:0": (37, 43, {"direction": 1, "stationOrder": 13}),
            "R130:1": (12, 3678, {"direction": 0, "stationOrder": 13}),
        })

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
    def test_rejects_swapped_route_groups(self):
        data = normalize()
        routes = data[2]

        regular_route = next(
            route for route in routes
            if route["group"] == "regular"
        )
        special_route = next(
            route for route in routes
            if route["group"] == "special"
        )

        regular_route["group"] = "special"
        special_route["group"] = "regular"

        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            write_assets(directory, data)

            with self.assertRaisesRegex(ValueError, "Incorrect group"):
                validate(directory)

    def test_write_report_includes_scope_gap_fills_and_missing_headways(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp) / "assets"
            report_path = Path(temp) / "data-report.md"
            write_assets(directory, self.data)
            result = validate(directory)
            write_report(report_path, *result)
            text = report_path.read_text(encoding="utf-8")
            self.assertIn("Bộ dữ liệu nền cố định", text)
            self.assertIn("không theo dõi xe thời gian thực", text)
            self.assertIn("ước tính", text)
            self.assertIn("535 Chợ Thủ Đức", text)
            self.assertIn("43 Công viên Lê Văn Tám", text)
            self.assertIn("3678 Ngã Tư 30/4", text)
            self.assertIn("62-4, DL02, Water Bus 01", text)
            table_rows = [line for line in text.splitlines() if line.startswith("| ") and not line.startswith("| RouteNo |")]
            self.assertEqual(len(table_rows), 129)
