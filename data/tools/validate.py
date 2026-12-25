"""Validate the TravelGo baseline and optionally write the route audit."""

import argparse
import hashlib
import json
import math
import re
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path

from normalize import ASSETS, GAP_FILLS, ROOT, counts, read_json

EXPECTED = {"routes": 129, "directions": 256, "stops": 4343, "stopVisits": 10462}
REPORT = ROOT / "docs/data-report.md"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def in_region(lat, lng):
    # Broad bounding box for the expanded HCMC service area, not an administrative polygon.
    return 10.3 <= lat <= 11.7 and 105.8 <= lng <= 107.6


def distance_m(lat1, lng1, lat2, lng2):
    angle = math.sin(math.radians(lat2 - lat1) / 2) ** 2
    angle += math.cos(math.radians(lat1)) * math.cos(math.radians(lat2)) * math.sin(math.radians(lng2 - lng1) / 2) ** 2
    return 12_742_000 * math.asin(math.sqrt(min(1, angle)))


def validate(directory):
    manifest = read_json(directory / "manifest.json")
    require(re.fullmatch(r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)", manifest["version"]), "Invalid version")
    require(datetime.fromisoformat(manifest["releasedAt"]).utcoffset() is not None, "Missing release timezone")
    names = ("stops.json", "directions.json", "routes.json")
    require(set(manifest["files"]) == set(names), "Unexpected manifest file list")
    datasets = []
    total_bytes = 0
    for name in names:
        payload = (directory / name).read_bytes()
        require(manifest["files"][name] == {"sizeBytes": len(payload), "sha256": hashlib.sha256(payload).hexdigest()},
                f"Invalid size or checksum: {name}")
        total_bytes += len(payload)
        datasets.append(json.loads(payload))
    stops, directions, routes = datasets
    require(total_bytes == manifest["sizeBytes"], "Invalid total file size")
    require(counts(*datasets) == manifest["counts"] == EXPECTED, "Unexpected counts")
    stop_lookup = {row["id"]: row for row in stops}
    route_lookup = {row["id"]: row for row in routes}
    require(len(stop_lookup) == len(stops) and 35 in stop_lookup, "Duplicate stop ID or missing stop 35")
    require(len(route_lookup) == len(routes), "Duplicate route ID")
    require(Counter(row["group"] for row in routes) == {"regular": 124, "special": 5}, "Unexpected route groups")
    for route in routes:
        route_type = route["type"]

        if route_type.startswith(("Phổ thông", "Công nhân")):
            expected_group = "regular"
        else:
            expected_group = "special"

        require(
            route["group"] == expected_group,
            f"Incorrect group for route {route['id']}",
        )
    for row in stops:
        require(in_region(row["lat"], row["lng"]), f"Stop {row['id']} outside service area")

    by_route = defaultdict(list)
    gaps = {}
    statistics = {}
    for row in directions:
        route_id, direction = row["routeId"], row["direction"]
        direction_id = row["id"]
        require(route_id in route_lookup and direction in (0, 1) and direction_id == f"R{route_id}:{direction}"
                and direction_id not in statistics, f"Invalid direction {direction_id}")
        by_route[route_id].append(direction_id)
        ids, orders, segments = row["stopIds"], row["stationOrders"], row["segments"]
        require(ids and len(ids) == len(orders) == len(segments), f"Inconsistent visits: {direction_id}")
        require(all(type(order) is int for order in orders) and all(a < b for a, b in zip(orders, orders[1:])),
                f"Invalid StationOrder: {direction_id}")
        require(all(stop_id in stop_lookup for stop_id in ids), f"Unknown stop: {direction_id}")
        require(row["name"] == f'{stop_lookup[ids[0]]["name"]} → {stop_lookup[ids[-1]]["name"]}',
                f"Incorrect terminal names: {direction_id}")
        require(segments[0]["pathPoints"] == "", f"First path must be empty: {direction_id}")
        warnings = []
        covered = 0
        for index, segment in enumerate(segments):
            path = segment["pathPoints"]
            if segment["synthesized"] is True:
                key = route_id, direction
                require(key not in gaps and not path and index + 1 < len(segments)
                        and not segments[index + 1]["pathPoints"], f"Invalid inferred visit: {direction_id}")
                source = segment["synthesizedFrom"]
                gaps[key] = orders[index], ids[index], source["direction"], source["stationOrder"]
            else:
                require(segment["synthesized"] is False and segment["synthesizedFrom"] is None,
                        f"Invalid synthesis metadata: {direction_id}")
            if path:
                covered += 1
                points = [tuple(map(float, point.split(","))) for point in path.split()]
                require(points and all(in_region(lat, lng) for lng, lat in points),
                        f"Invalid path coordinates: {direction_id}/{orders[index]}")
                lng, lat = points[0]
                previous = stop_lookup[ids[index - 1]]
                offset = distance_m(previous["lat"], previous["lng"], lat, lng)
                if offset > 150:
                    warnings.append(f'{direction_id} ô {orders[index]}: lệch {offset:.0f} m')
        statistics[direction_id] = covered, len(ids) - 1, warnings
    require(gaps == GAP_FILLS, "Unexpected inferred visits")
    for row in routes:
        route_id = row["id"]
        expected_directions = 1 if row["routeNo"] in ("DL01", "DL02") else 2
        require(len(by_route[route_id]) == expected_directions and row["directionIds"] == by_route[route_id],
                f"Incorrect route directions: {route_id}")
        if row["routeNo"] in ("62-4", "DL02", "Water Bus 01"):
            require(row["headwayMinutes"] is None, f"Expected missing headway: {route_id}")
    for route_id, value in {24: 15000, 82: 23000, 134: 15000}.items():
        require(route_lookup[route_id]["fare"] == {"status": "normal", "amountVnd": value}, f"Incorrect fare: {route_id}")
    require(route_lookup[336]["fare"] == {"status": "fareConflict", "amountVnd": 330000, "rawText": "330000 VND"},
            "Route 336 fare conflict must preserve the source")
    require(next(row for row in routes if row["routeNo"] == "DL02")["fare"] == {"status": "fareMissing"},
            "DL02 must have a missing fare")
    return routes, directions, statistics, sum(row["address"] == "" for row in stops)


def cell(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def write_report(path, routes, directions, statistics, empty_addresses):
    names = {row["id"]: row["name"] for row in directions}
    regular_count = sum(1 for row in routes if row["group"] == "regular")
    special_count = len(routes) - regular_count
    missing_headway_routes = [row for row in routes if row["headwayMinutes"] is None]
    missing_headway = ", ".join(row["routeNo"] for row in missing_headway_routes)
    regular_missing = ", ".join(row["routeNo"] for row in missing_headway_routes if row["group"] == "regular")
    lines = [
        "# Báo cáo kiểm định dữ liệu nền TravelGo",
        "",
        "129 tuyến · 256 chiều · 4.343 trạm · 10.462 lượt trạm.",
        "",
        f"**Phạm vi dữ liệu nền:** Bộ dữ liệu nền cố định ({len(routes)} tuyến: {regular_count} Tuyến phổ thông và {special_count} Tuyến đặc biệt), không theo dõi xe thời gian thực; mọi thời lượng di chuyển và thời gian chờ đều là ước tính.",
        "",
        "- R8 chiều 0 bổ sung trạm 535 Chợ Thủ Đức ở ô 13, đối chiếu chiều 1 ô 56.",
        "- R57 chiều 0 bổ sung trạm 43 Công viên Lê Văn Tám ở ô 37, đối chiếu chiều 1 ô 13.",
        "- R130 chiều 1 bổ sung trạm 3678 Ngã Tư 30/4 ở ô 12, đối chiếu chiều 0 ô 13.",
        f"- {len(missing_headway_routes)} tuyến thiếu giãn cách: {missing_headway} (dùng thời gian chờ mặc định khi tìm đường cho tuyến phổ thông `{regular_missing}`).",
        "",
        "Bỏ StationCode vì toàn bộ rỗng. Bỏ StationType vì chưa rõ ý nghĩa và có 445 giá trị null.",
        f"Số địa chỉ rỗng trong snapshot: {empty_addresses} (ticket dự kiến 9). Địa chỉ lấy nguyên văn từ nguồn.",
        "Giữ các lượt liên tiếp có cùng tọa độ. Ngày thu thập nguồn chưa được xác minh.",
        "Hai đoạn kề mỗi lượt suy ra được để rỗng theo ADR-0007. Các đoạn khác lệch đầu đoạn quá 150 m được giữ nguyên và ghi cảnh báo.",
        "",
        "| RouteNo | RouteId | Nhóm | Chiều và đầu cuối | Giá vé (VNĐ) | Giãn cách (phút) | Giờ hoạt động | Độ phủ hình dạng theo chiều | Cảnh báo |",
        "|---|---:|---|---|---|---|---|---|---|",
    ]
    for row in routes:
        direction_ids = row["directionIds"]
        coverage = []
        warnings = []
        for direction_id in direction_ids:
            covered, total, offsets = statistics[direction_id]
            percentage = f"{covered / total:.1%}" if total else "—"
            coverage.append(f"{direction_id} {covered}/{total} ({percentage})")
            warnings.extend(offsets)
        fare = row["fare"]
        if fare["status"] != "normal":
            warnings.insert(0, fare["status"])
        hours = row["operatingHours"]
        if "rawText" in hours:
            operating = hours["rawText"] or "—"
            if hours["rawText"]:
                warnings.insert(0, "Giờ giữ nguyên văn")
        else:
            start, end = hours["startMinutes"], hours["endMinutes"]
            operating = f"{start // 60:02}:{start % 60:02}–{end // 60:02}:{end % 60:02}"
        fields = [row["routeNo"], row["id"], "Phổ thông" if row["group"] == "regular" else "Đặc biệt",
                  "<br>".join(f"{key} {names[key]}" for key in direction_ids),
                  fare.get("rawText", fare.get("amountVnd", "—")), row["headwayMinutes"] or "—",
                  operating, "<br>".join(coverage), "<br>".join(warnings) or "—"]
        lines.append("| " + " | ".join(map(cell, fields)) + " |")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=ASSETS)
    parser.add_argument("--report", nargs="?", type=Path, const=REPORT)
    args = parser.parse_args()
    try:
        result = validate(args.assets)
        if args.report:
            write_report(args.report, *result)
    except (ValueError, OSError, TypeError, KeyError, IndexError, StopIteration) as error:
        print(f"Validation failed: {error}", file=sys.stderr)
        return 1
    print(f"Baseline valid: {EXPECTED}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
