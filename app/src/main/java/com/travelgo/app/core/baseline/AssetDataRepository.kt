package com.travelgo.app.core.baseline

import android.content.Context
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetFile
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.SemVer
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.core.model.bytesToHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.security.MessageDigest
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal val REQUIRED_BASELINE_FILES = setOf(
    "manifest.json",
    "stops.json",
    "directions.json",
    "routes.json"
)

internal object BaselineDataParser {
    fun loadFromDirectory(dir: File): BaselineData {
        require(dir.isDirectory) { "Baseline directory does not exist: ${dir.path}" }
        for (name in REQUIRED_BASELINE_FILES) {
            val file = File(dir, name)
            require(file.isFile) { "Missing required baseline file: $name" }
        }
        return parse { name -> File(dir, name).readBytes() }
    }

    fun parse(readFile: (String) -> ByteArray): BaselineData {
        val manifestJson = Json.parseToJsonElement(readFile("manifest.json").decodeToString()).jsonObject
        val files = manifestJson.getValue("files").jsonObject.mapValues { (_, value) ->
            val file = value.jsonObject
            DatasetFile(file.long("sizeBytes"), file.text("sha256"))
        }
        require(files.keys == setOf("stops.json", "directions.json", "routes.json"))
        val datasets = files.mapValues { (name, file) ->
            val bytes = readFile(name)
            val hash = bytesToHex(MessageDigest.getInstance("SHA-256").digest(bytes))
            require(bytes.size.toLong() == file.sizeBytes && hash == file.sha256) {
                "Invalid baseline checksum: $name"
            }
            Json.parseToJsonElement(bytes.decodeToString()).jsonArray
        }
        val totals = manifestJson.getValue("counts").jsonObject
        val manifest = DatasetManifest(
            manifestJson.text("version"), manifestJson.text("releasedAt"),
            manifestJson.long("sizeBytes"), files,
            DatasetCounts(totals.int("routes"), totals.int("directions"), totals.int("stops"), totals.int("stopVisits")),
            manifestJson["collectedAt"]?.jsonPrimitive?.contentOrNull
        )
        require(SemVer.parseOrNull(manifest.version) != null) { "Invalid baseline semver: ${manifest.version}" }
        require(manifest.sizeBytes == files.values.sumOf { it.sizeBytes })
        val stops = datasets.getValue("stops.json").map {
            val row = it.jsonObject
            Stop(
                row.int("id"), row.text("name"), row.text("address"),
                LatLng(row.double("lat"), row.double("lng")), row.text("searchKey")
            )
        }
        val directions = datasets.getValue("directions.json").map {
            val row = it.jsonObject
            val ids = row.getValue("stopIds").jsonArray
            val orders = row.getValue("stationOrders").jsonArray
            val segments = row.getValue("segments").jsonArray
            require(ids.size >= 2 && ids.size == orders.size && ids.size == segments.size)
            val visits = ids.indices.map { index ->
                val segment = segments[index].jsonObject
                val path = segment.text("pathPoints").trim().let { text ->
                    if (text.isEmpty()) emptyList() else text.split(Regex("\\s+")).map { point ->
                        val coordinates = point.split(",")
                        require(coordinates.size == 2)
                        LatLng(coordinates[1].toDouble(), coordinates[0].toDouble())
                    }
                }
                if (index == 0) {
                    require(path.isEmpty()) { "First visit path must be empty: ${row.text("id")}" }
                } else {
                    require(path.size >= 2) { "Missing pathPoints at index $index in ${row.text("id")}" }
                }
                StopVisit(
                    ids[index].jsonPrimitive.int,
                    orders[index].jsonPrimitive.int,
                    ShapeSegment(path, path.zipWithNext().sumOf { (a, b) -> distanceMeters(a, b) })
                )
            }
            require(visits.zipWithNext().all { (a, b) -> b.stationOrder == a.stationOrder + 1 }) {
                "Non-contiguous stationOrder in ${row.text("id")}"
            }
            RouteDirection(row.text("id"), row.int("routeId"), row.int("direction"), row.text("name"), visits)
        }
        val routes = datasets.getValue("routes.json").map {
            val row = it.jsonObject
            val fareVnd = row.int("fareVnd")
            require(fareVnd > 0) { "fareVnd must be positive for route ${row.int("id")}" }
            val headwayArray = row.getValue("headwayMinutes").jsonArray
            require(headwayArray.size == 2)
            val headway = Headway(headwayArray[0].jsonPrimitive.int, headwayArray[1].jsonPrimitive.int)
            require(headway.minimum > 0 && headway.maximum >= headway.minimum) {
                "Invalid headway for route ${row.int("id")}"
            }
            val hours = row.getValue("operatingHours").jsonObject
            val operatingHours = OperatingHours(hours.int("startMinutes"), hours.int("endMinutes"))
            require(operatingHours.startMinutes in 0 until operatingHours.endMinutes && operatingHours.endMinutes <= 1440) {
                "Invalid operatingHours for route ${row.int("id")}"
            }
            val directionIds = row.getValue("directionIds").jsonArray.map { id -> id.jsonPrimitive.content }
            require(directionIds.size == 2) { "Route ${row.int("id")} must have 2 directions" }
            Route(
                id = row.int("id"),
                routeNo = row.text("routeNo"),
                name = row.text("name"),
                type = row.text("type"),
                operator = row.text("operator"),
                fareVnd = fareVnd,
                headway = headway,
                operatingHours = operatingHours,
                timeOfTrip = row.text("timeOfTrip"),
                totalTrip = row.text("totalTrip"),
                timetableIn = row.text("timetableIn"),
                timetableOut = row.text("timetableOut"),
                directionIds = directionIds
            )
        }
        require(stops.isNotEmpty() && directions.isNotEmpty() && routes.isNotEmpty())
        val stopIds = stops.map { it.id }.toSet()
        val directionLookup = directions.associateBy { it.id }
        val routeIds = routes.map { it.id }.toSet()
        require(stopIds.size == stops.size && directionLookup.size == directions.size && routeIds.size == routes.size)
        val usedStopIds = HashSet<Int>()
        require(directions.all { direction ->
            direction.routeId in routeIds && direction.visits.all { visit ->
                usedStopIds += visit.stopId
                visit.stopId in stopIds
            }
        })
        require(usedStopIds == stopIds) { "Baseline contains orphan stops" }
        require(routes.all { route ->
            route.directionIds.toSet() == directions.filter { it.routeId == route.id }.map { it.id }.toSet()
        })
        require(manifest.counts == DatasetCounts(routes.size, directions.size, stops.size, directions.sumOf { it.visits.size }))
        return BaselineData(manifest, stops, directions, routes)
    }
}

class AssetDataRepository(
    private val readAsset: (String) -> ByteArray
) : DataRepository {
    constructor(context: Context) : this({ name ->
        context.applicationContext.assets.open("baseline/$name").use { it.readBytes() }
    })

    private val mutex = Mutex()
    private var cached: BaselineData? = null

    override suspend fun loadBaseline(): BaselineData = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            BaselineDataParser.parse(readAsset).also { cached = it }
        }
    }
}

private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int
private fun JsonObject.long(key: String) = getValue(key).jsonPrimitive.long
private fun JsonObject.double(key: String) = getValue(key).jsonPrimitive.double

private fun distanceMeters(a: LatLng, b: LatLng): Double {
    val latitude = Math.toRadians(b.latitude - a.latitude)
    val longitude = Math.toRadians(b.longitude - a.longitude)
    val value = sin(latitude / 2).pow(2) +
        cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(longitude / 2).pow(2)
    return 12_742_000 * asin(sqrt(value.coerceIn(0.0, 1.0)))
}
