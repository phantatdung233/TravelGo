"""Generate reproducible, strictly complete TravelGo baseline assets with Python 3.11+."""

import argparse
import hashlib
import json
import re
import unicodedata
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
RAW = ROOT / "tools/baseline-data/raw"
ASSETS = ROOT / "app/src/main/assets/baseline"
VERSION = "1.0.0"
RELEASED_AT = "2026-11-29T00:00:00+07:00"
REGULAR_TYPE_PREFIXES = ("Phổ thông", "Công nhân")
TRIP_TIME_RE = re.compile(r"\d+(?:\s*-\s*\d+)?")


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def search_key(value):
    value = unicodedata.normalize("NFD", value.casefold().replace("đ", "d"))
    return " ".join("".join(c for c in value if not unicodedata.combining(c)).split())


def parse_fare_vnd(value):
    if not value:
        return None
    match = re.fullmatch(r"(\d+|\d{1,3}(?:,\d{3})+)\s*VN[ĐD]", value.strip())
    if not match:
        return None
    amount = int(match[1].replace(",", ""))
    return amount if amount > 0 else None


def parse_headway(value):
    if not value:
        return None
    match = re.fullmatch(r"(\d+)(?:\s*-\s*(\d+))?", value.strip())
    if not match:
        return None
    minimum = int(match[1])
    maximum = int(match[2] or match[1])
    if minimum <= 0 or maximum < minimum:
        return None
    return [minimum, maximum]


def parse_hours(value):
    if not value:
        return None
    match = re.fullmatch(r"([01]\d|2[0-3]):([0-5]\d)\s*-\s*([01]\d|2[0-3]):([0-5]\d)", value.strip())
    if not match:
        return None
    hours, minutes, end_hours, end_minutes = map(int, match.groups())
    start = hours * 60 + minutes
    end = end_hours * 60 + end_minutes
    if not (0 <= start < end <= 1440):
        return None
    return {"startMinutes": start, "endMinutes": end}


def has_complete_path(path_text):
    points = path_text.strip().split()
    return len(points) >= 2


def counts(stops, directions, routes):
    return {"routes": len(routes), "directions": len(directions), "stops": len(stops),
            "stopVisits": sum(len(row["stopIds"]) for row in directions)}


def normalize(raw=RAW):
    all_stops = {}
    visits = defaultdict(dict)
    for row in read_json(raw / "stations.xyz"):
        stop_id = row["StationId"]
        stop = {"id": stop_id, "name": row["StationName"], "address": row["Address"],
                "lat": row["Lat"], "lng": row["Lng"],
                "searchKey": search_key(f'{row["StationName"]} {row["Address"]}')}
        existing = all_stops.setdefault(stop_id, stop)
        if (existing["lat"], existing["lng"]) != (stop["lat"], stop["lng"]):
            raise ValueError(f"Inconsistent coordinates for stop {stop_id}")
        key = row["RouteId"], row["StationDirection"]
        order = row["StationOrder"]
        if order in visits[key]:
            raise ValueError(f"Duplicate StationOrder {order} for {key}")
        visits[key][order] = (stop_id, (row["pathPoints"] or "").strip())

    # Lọc các chiều tuyến đủ trạm (>= 2), liên tục StationOrder (không hổng trạm giữa tuyến)
    # và có đầy đủ đoạn hình dạng cho mọi lượt sau lượt đầu.
    candidate_directions = defaultdict(dict)
    for (route_id, direction), rows in sorted(visits.items()):
        if direction not in (0, 1):
            continue
        orders = sorted(rows)
        if len(orders) < 2:
            continue
        if orders != list(range(orders[0], orders[0] + len(orders))):
            continue
        if any(not has_complete_path(rows[order][1]) for order in orders[1:]):
            continue
        ids = [rows[order][0] for order in orders]
        if any(not str(all_stops[sid]["name"]).strip() for sid in ids):
            continue
        segments = [{"pathPoints": rows[order][1] if idx > 0 else ""} for idx, order in enumerate(orders)]
        candidate_directions[route_id][direction] = {
            "id": f"R{route_id}:{direction}",
            "routeId": route_id,
            "direction": direction,
            "name": f'{all_stops[ids[0]]["name"]} → {all_stops[ids[-1]]["name"]}',
            "stationOrders": orders,
            "stopIds": ids,
            "segments": segments,
        }

    schedules = {row["RouteId"]: row for row in read_json(raw / "routes.xyz")}
    routes = []
    directions = []
    used_stop_ids = set()

    for row in sorted(read_json(raw / "routeinfo.xyz"), key=lambda row: row["RouteId"]):
        route_id = row["RouteId"]
        route_type = str(row.get("Type", "")).strip()
        if not route_type.startswith(REGULAR_TYPE_PREFIXES):
            continue
        fare_vnd = parse_fare_vnd(row.get("NormalTicket"))
        headway = parse_headway(row.get("Headway"))
        hours = parse_hours(row.get("OperationTime"))
        time_of_trip = str(row.get("TimeOfTrip", "")).strip()
        operator = str(row.get("Orgs", "")).strip()
        dirs_for_route = candidate_directions.get(route_id, {})
        if (
            fare_vnd is None
            or headway is None
            or hours is None
            or not TRIP_TIME_RE.fullmatch(time_of_trip)
            or not operator
            or set(dirs_for_route) != {0, 1}
        ):
            continue
        schedule = schedules[route_id]
        route_dirs = [dirs_for_route[0], dirs_for_route[1]]
        directions.extend(route_dirs)
        for d in route_dirs:
            used_stop_ids.update(d["stopIds"])
        routes.append({
            "id": route_id,
            "routeNo": row["RouteNo"],
            "name": row["RouteName"],
            "type": route_type,
            "operator": operator,
            "fareVnd": fare_vnd,
            "headwayMinutes": headway,
            "operatingHours": hours,
            "timeOfTrip": time_of_trip,
            "totalTrip": row["TotalTrip"],
            "timetableIn": schedule["TimeTableIn"],
            "timetableOut": schedule["TimeTableOut"],
            "directionIds": [d["id"] for d in route_dirs],
        })

    directions.sort(key=lambda d: (d["routeId"], d["direction"]))
    kept_stops = [all_stops[sid] for sid in sorted(used_stop_ids)]
    return kept_stops, directions, routes


def write_assets(output, data):
    output.mkdir(parents=True, exist_ok=True)
    files = {}
    for name, rows in zip(("stops.json", "directions.json", "routes.json"), data, strict=True):
        payload = (json.dumps(rows, ensure_ascii=False, separators=(",", ":")) + "\n").encode("utf-8")
        (output / name).write_bytes(payload)
        files[name] = {"sizeBytes": len(payload), "sha256": hashlib.sha256(payload).hexdigest()}
    manifest = {"version": VERSION, "releasedAt": RELEASED_AT,
                "sizeBytes": sum(file["sizeBytes"] for file in files.values()),
                "files": files, "counts": counts(*data)}
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--raw", type=Path, default=RAW)
    parser.add_argument("--output", type=Path, default=ASSETS)
    args = parser.parse_args()
    write_assets(args.output, normalize(args.raw))
