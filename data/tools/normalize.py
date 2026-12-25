"""Generate reproducible TravelGo baseline assets with Python 3.11+."""

import argparse
import hashlib
import json
import re
import unicodedata
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "data/raw"
ASSETS = ROOT / "app/src/main/assets/baseline"
VERSION = "1.0.0"
RELEASED_AT = "2026-11-29T00:00:00+07:00"
# Values are (missing order, stop ID, source direction, source order).
GAP_FILLS = {(8, 0): (13, 535, 1, 56), (57, 0): (37, 43, 1, 13),
             (130, 1): (12, 3678, 0, 13)}


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def search_key(value):
    value = unicodedata.normalize("NFD", value.casefold().replace("đ", "d"))
    return " ".join("".join(c for c in value if not unicodedata.combining(c)).split())


def parse_fare(value, route_id):
    if not value:
        return {"status": "fareMissing"}
    match = re.fullmatch(r"(\d+|\d{1,3}(?:,\d{3})+)\s*VN[ĐD]", value.strip())
    if not match:
        raise ValueError(f"Route {route_id}: unexpected fare {value!r}")
    amount = int(match[1].replace(",", ""))
    if route_id == 336:
        return {"status": "fareConflict", "amountVnd": amount, "rawText": value}
    return {"status": "normal", "amountVnd": amount}


def parse_headway(value):
    if not value:
        return None
    match = re.fullmatch(r"(\d+)(?:\s*-\s*(\d+))?", value.strip())
    if not match:
        return {"rawText": value}
    return [int(match[1]), int(match[2] or match[1])]


def parse_hours(value):
    match = re.fullmatch(r"([01]\d|2[0-3]):([0-5]\d)\s*-\s*([01]\d|2[0-3]):([0-5]\d)", value.strip())
    if not match:
        return {"rawText": value}
    hours, minutes, end_hours, end_minutes = map(int, match.groups())
    return {"startMinutes": hours * 60 + minutes, "endMinutes": end_hours * 60 + end_minutes}


def counts(stops, directions, routes):
    return {"routes": len(routes), "directions": len(directions), "stops": len(stops),
            "stopVisits": sum(len(row["stopIds"]) for row in directions)}


def normalize(raw=RAW):
    stops = {}
    visits = defaultdict(dict)
    for row in read_json(raw / "stations.xyz"):
        stop_id = row["StationId"]
        stop = {"id": stop_id, "name": row["StationName"], "address": row["Address"],
                "lat": row["Lat"], "lng": row["Lng"],
                "searchKey": search_key(f'{row["StationName"]} {row["Address"]}')}
        existing = stops.setdefault(stop_id, stop)
        if (existing["lat"], existing["lng"]) != (stop["lat"], stop["lng"]):
            raise ValueError(f"Inconsistent coordinates for stop {stop_id}")
        key = row["RouteId"], row["StationDirection"]
        order = row["StationOrder"]
        if order in visits[key]:
            raise ValueError(f"Duplicate StationOrder {order} for {key}")
        visits[key][order] = (stop_id, row["pathPoints"] or "")

    for (route_id, direction), (order, stop_id, source, source_order) in GAP_FILLS.items():
        target = visits[route_id, direction]
        if order in target or visits[route_id, source][source_order][0] != stop_id:
            raise ValueError(f"Unexpected source data for R{route_id}/{direction}/{order}")
        target[order] = (stop_id, "")

    directions = []
    route_directions = defaultdict(list)
    for (route_id, direction), rows in sorted(visits.items()):
        direction_id = f"R{route_id}:{direction}"
        orders = sorted(rows)
        ids = [rows[order][0] for order in orders]
        gap = GAP_FILLS.get((route_id, direction))
        segments = []
        for index, order in enumerate(orders):
            synthesized = gap is not None and order == gap[0]
            # Both segments adjoining a synthesized stop are illustrative.
            illustrative = gap is not None and (synthesized or (index and orders[index - 1] == gap[0]))
            segments.append({
                "pathPoints": rows[order][1] if index and not illustrative else "",
                "synthesized": synthesized,
                "synthesizedFrom": {"direction": gap[2], "stationOrder": gap[3]} if synthesized else None,
            })
        directions.append({"id": direction_id, "routeId": route_id, "direction": direction,
                           "name": f'{stops[ids[0]]["name"]} → {stops[ids[-1]]["name"]}',
                           "stationOrders": orders, "stopIds": ids, "segments": segments})
        route_directions[route_id].append(direction_id)

    schedules = {row["RouteId"]: row for row in read_json(raw / "routes.xyz")}
    routes = []
    for row in sorted(read_json(raw / "routeinfo.xyz"), key=lambda row: row["RouteId"]):
        route_id = row["RouteId"]
        schedule = schedules[route_id]
        routes.append({
            "id": route_id, "routeNo": row["RouteNo"], "name": row["RouteName"],
            "type": row["Type"], "group": "regular" if row["Type"].startswith(("Phổ thông", "Công nhân")) else "special",
            "operator": row["Orgs"], "fare": parse_fare(row.get("NormalTicket"), route_id),
            "headwayMinutes": parse_headway(row["Headway"]), "operatingHours": parse_hours(row["OperationTime"]),
            "timeOfTrip": row["TimeOfTrip"], "totalTrip": row["TotalTrip"],
            "timetableIn": schedule["TimeTableIn"], "timetableOut": schedule["TimeTableOut"],
            "directionIds": route_directions[route_id],
        })
    return [stops[key] for key in sorted(stops)], directions, routes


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
