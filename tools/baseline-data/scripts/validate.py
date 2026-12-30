"""Validate the TravelGo strict-complete baseline and optionally write the route audit."""

import argparse
import hashlib
import json
import math
import re
import sys
from collections import defaultdict
from datetime import datetime
from pathlib import Path

from normalize import ASSETS, ROOT, counts, read_json

EXPECTED = {"routes": 118, "directions": 236, "stops": 4279, "stopVisits": 9888}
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
    require(counts(*datasets) == manifest["counts"] == EXPECTED, f"Unexpected counts: {counts(*datasets)} != {EXPECTED}")
    stop_lookup = {row["id"]: row for row in stops}
    route_lookup = {row["id"]: row for row in routes}
    require(len(stop_lookup) == len(stops) and 35 in stop_lookup, "Duplicate stop ID or missing stop 35")
    require(len(route_lookup) == len(routes), "Duplicate route ID")
    for route in routes:
        require("group" not in route, f"Unexpected group field on route {route['id']}")
        require(route["type"].startswith(("Phổ thông", "Công nhân")),
                f"Non-regular route must be excluded: {route['routeNo']} ({route['type']})")
        fare_vnd = route.get("fareVnd")
        require(type(fare_vnd) is int and fare_vnd > 0 and "fare" not in route,
                f"Invalid fareVnd on route {route['routeNo']}")
        headway = route.get("headwayMinutes")
        require(
            isinstance(headway, list) and len(headway) == 2
            and all(type(v) is int and v > 0 for v in headway)
            and headway[0] <= headway[1],
            f"Invalid headwayMinutes on route {route['routeNo']}: {headway!r}",
        )
        hours = route.get("operatingHours")
        require(
            isinstance(hours, dict) and set(hours) == {"startMinutes", "endMinutes"}
            and all(type(v) is int for v in hours.values())
            and 0 <= hours["startMinutes"] < hours["endMinutes"] <= 1440,
            f"Invalid operatingHours on route {route['routeNo']}: {hours!r}",
        )
        require(
            re.fullmatch(r"\d+(?:\s*-\s*\d+)?", str(route.get("timeOfTrip", "")).strip()) is not None,
            f"Invalid timeOfTrip on route {route['routeNo']}: {route.get('timeOfTrip')!r}",
        )
        require(bool(str(route.get("operator", "")).strip()), f"Missing operator on route {route['routeNo']}")
    for row in stops:
        require(in_region(row["lat"], row["lng"]), f"Stop {row['id']} outside service area")
        require(bool(str(row.get("name", "")).strip()), f"Blank stop name: {row['id']}")

    by_route = defaultdict(list)
    used_stops = set()
    statistics = {}
    for row in directions:
        route_id, direction = row["routeId"], row["direction"]
        direction_id = row["id"]
        require(route_id in route_lookup and direction in (0, 1) and direction_id == f"R{route_id}:{direction}"
                and direction_id not in statistics, f"Invalid direction {direction_id}")
        by_route[route_id].append(direction_id)
        ids, orders, segments = row["stopIds"], row["stationOrders"], row["segments"]
        require(len(ids) >= 2 and len(ids) == len(orders) == len(segments), f"Inconsistent visits: {direction_id}")
        require(
            all(type(order) is int for order in orders)
            and orders == list(range(orders[0], orders[0] + len(orders))),
            f"Non-contiguous StationOrder: {direction_id}",
        )
        require(all(stop_id in stop_lookup for stop_id in ids), f"Unknown stop: {direction_id}")
        used_stops.update(ids)
        require(row["name"] == f'{stop_lookup[ids[0]]["name"]} → {stop_lookup[ids[-1]]["name"]}',
                f"Incorrect terminal names: {direction_id}")
        require(segments[0]["pathPoints"] == "", f"First path must be empty: {direction_id}")
        warnings = []
        covered = 0
        for index, segment in enumerate(segments):
            require(set(segment) == {"pathPoints"}, f"Unexpected segment keys in {direction_id}: {set(segment)}")
            path = segment["pathPoints"]
            if index > 0:
                require(bool(path.strip()), f"Missing pathPoints in {direction_id}/{orders[index]}")
                points = [tuple(map(float, point.split(","))) for point in path.split()]
                require(len(points) >= 2 and all(in_region(lat, lng) for lng, lat in points),
                        f"Invalid path coordinates: {direction_id}/{orders[index]}")
                covered += 1
                lng, lat = points[0]
                previous = stop_lookup[ids[index - 1]]
                offset = distance_m(previous["lat"], previous["lng"], lat, lng)
                if offset > 150:
                    warnings.append(f'{direction_id} ô {orders[index]}: lệch {offset:.0f} m')
        statistics[direction_id] = covered, len(ids) - 1, warnings

    require(used_stops == set(stop_lookup), f"Found {len(stop_lookup) - len(used_stops)} orphan stops")
    for row in routes:
        route_id = row["id"]
        require(len(by_route[route_id]) == 2 and row["directionIds"] == by_route[route_id],
                f"Route must have exactly 2 directions: {route_id}")
    for route_id, value in {24: 15000, 134: 15000}.items():
        require(route_lookup[route_id]["fareVnd"] == value, f"Incorrect fareVnd: {route_id}")
    return routes, directions, statistics, sum(row["address"] == "" for row in stops)


def cell(value):
    return str(value).replace("|", "\\|").replace("\n", " ")


def write_report(path, routes, directions, statistics, empty_addresses):
    names = {row["id"]: row["name"] for row in directions}
    lines = [
        "# Báo cáo kiểm định dữ liệu nền TravelGo",
        "",
        f"{len(routes)} tuyến · {len(directions)} chiều · {EXPECTED['stops']:,} trạm · {EXPECTED['stopVisits']:,} lượt trạm.".replace(",", "."),
        "",
        f"**Phạm vi dữ liệu nền:** Bộ dữ liệu nền đã lọc sạch ({len(routes)} tuyến xe buýt phổ thông đầy đủ 2 chiều, giá vé, giãn cách, giờ hoạt động và hình dạng đường), không theo dõi xe thời gian thực; mọi thời lượng di chuyển và thời gian chờ đều là ước tính.",
        "",
        "Các tuyến đặc biệt, chỉ có 1 chiều, thiếu/xung đột giá vé, thiếu/lỗi giãn cách, thiếu giờ hoạt động, thiếu trạm gốc hoặc thiếu đoạn hình dạng (`08`, `36`, `60-3`, `62-4`, `62-5`, `70-3`, `90`, `DL01`, `DL02`, `Water Bus 01`, `Tuyến Phà 01`) và các trạm mồ côi đã được loại khỏi bộ dữ liệu nền.",
        "",
        f"Số địa chỉ rỗng trong snapshot: {empty_addresses}. Các đoạn lệch đầu đoạn quá 150 m được giữ nguyên và ghi cảnh báo.",
        "",
        "| RouteNo | RouteId | Loại tuyến | Chiều và đầu cuối | Giá vé (VNĐ) | Giãn cách (phút) | Giờ hoạt động | Độ phủ hình dạng theo chiều | Cảnh báo |",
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
        hours = row["operatingHours"]
        start, end = hours["startMinutes"], hours["endMinutes"]
        operating = f"{start // 60:02}:{start % 60:02}–{end // 60:02}:{end % 60:02}"
        fields = [row["routeNo"], row["id"], row["type"],
                  "<br>".join(f"{key} {names[key]}" for key in direction_ids),
                  row["fareVnd"], row["headwayMinutes"],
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
