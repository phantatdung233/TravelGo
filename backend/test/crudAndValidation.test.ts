import { describe, expect, it } from "vitest";
import { ValidationService } from "../src/services/validationService.js";
import { createTestContext, seedMinimalRoute } from "./helpers.js";

describe("Admin CRUD (routes, stops, directions) & publish validation", () => {
  it("supports Routes CRUD, auto-creating 2 directions, and q/status/category filtering", async () => {
    const ctx = await createTestContext();
    try {
      await seedMinimalRoute(ctx.db);

      const createRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routes",
        headers: ctx.authHeader,
        payload: {
          routeNo: "D4",
          name: "Vinhomes Grand Park - Bến xe buýt Sài Gòn",
          type: "Phổ thông - Có trợ giá",
          operator: "Công ty TNHH Vận tải sinh thái VinBus",
          fareVnd: 7000,
          headwayMin: 15,
          headwayMax: 20,
          startMinutes: 300,
          endMinutes: 1320,
          timeOfTrip: "60",
          totalTrip: "90",
          status: "DRAFT",
        },
      });
      expect(createRes.statusCode).toBe(201);
      const created = createRes.json();
      expect(created.routeNo).toBe("D4");
      expect(created.status).toBe("DRAFT");
      expect(created.directions).toHaveLength(2);
      expect(created.directions.map((d: { id: string }) => d.id)).toEqual([
        `R${created.id}:0`,
        `R${created.id}:1`,
      ]);

      const draftList = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/routes?status=DRAFT",
        headers: ctx.authHeader,
      });
      expect(draftList.statusCode).toBe(200);
      expect(draftList.json().total).toBe(1);
      expect(draftList.json().items[0].routeNo).toBe("D4");

      const vinbusList = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/routes?category=vinbus",
        headers: ctx.authHeader,
      });
      expect(vinbusList.statusCode).toBe(200);
      expect(vinbusList.json().total).toBe(1);
      expect(vinbusList.json().items[0].routeNo).toBe("D4");

      const subsidizedList = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/routes?category=subsidized",
        headers: ctx.authHeader,
      });
      expect(subsidizedList.statusCode).toBe(200);
      expect(subsidizedList.json().total).toBe(2);

      const searchRes = await ctx.app.inject({
        method: "GET",
        url: "/api/admin/routes?q=cho+lon",
        headers: ctx.authHeader,
      });
      expect(searchRes.statusCode).toBe(200);
      expect(searchRes.json().total).toBe(1);
      expect(searchRes.json().items[0].routeNo).toBe("01");

      const updateRes = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${created.id}`,
        headers: ctx.authHeader,
        payload: { fareVnd: 8000, status: "ARCHIVED" },
      });
      expect(updateRes.statusCode).toBe(200);
      expect(updateRes.json().fareVnd).toBe(8000);
      expect(updateRes.json().status).toBe("ARCHIVED");

      const deleteRes = await ctx.app.inject({
        method: "DELETE",
        url: `/api/admin/routes/${created.id}`,
        headers: ctx.authHeader,
      });
      expect(deleteRes.statusCode).toBe(200);
      expect(deleteRes.json()).toEqual({ deleted: true });

      const getDeleted = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/routes/${created.id}`,
        headers: ctx.authHeader,
      });
      expect(getDeleted.statusCode).toBe(404);
    } finally {
      await ctx.close();
    }
  });

  it("supports Stops CRUD and returns 409 STOP_IN_USE with referencingRoutes when referenced", async () => {
    const ctx = await createTestContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const createStop = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/stops",
        headers: ctx.authHeader,
        payload: {
          name: "Công viên 23/9",
          address: "Đường Phạm Ngũ Lão, Quận 1",
          lat: 10.7689,
          lng: 106.6935,
        },
      });
      expect(createStop.statusCode).toBe(201);
      const createdStop = createStop.json();
      expect(createdStop.searchKey).toBe(
        "cong vien 23/9 duong pham ngu lao, quan 1",
      );
      expect(createdStop.routeRefs).toEqual([]);

      const updateStop = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/stops/${createdStop.id}`,
        headers: ctx.authHeader,
        payload: {
          name: "Công viên 23 Tháng 9",
          address: "Quận 1, TP.HCM",
          lat: 10.7691,
          lng: 106.694,
        },
      });
      expect(updateStop.statusCode).toBe(200);
      expect(updateStop.json().searchKey).toBe("cong vien 23 thang 9 quan 1, tp.hcm");

      const refStopDetail = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops/${seeded.stopAId}`,
        headers: ctx.authHeader,
      });
      expect(refStopDetail.statusCode).toBe(200);
      expect(refStopDetail.json().routeRefs).toEqual([
        { routeId: seeded.routeId, routeNo: "01", direction: 0 },
        { routeId: seeded.routeId, routeNo: "01", direction: 1 },
      ]);

      const conflictDel = await ctx.app.inject({
        method: "DELETE",
        url: `/api/admin/stops/${seeded.stopAId}`,
        headers: ctx.authHeader,
      });
      expect(conflictDel.statusCode).toBe(409);
      const conflictBody = conflictDel.json();
      expect(conflictBody.error).toBe("STOP_IN_USE");
      expect(conflictBody.referencingRoutes).toEqual([
        { routeId: seeded.routeId, routeNo: "01", direction: 0 },
        { routeId: seeded.routeId, routeNo: "01", direction: 1 },
      ]);

      const okDel = await ctx.app.inject({
        method: "DELETE",
        url: `/api/admin/stops/${createdStop.id}`,
        headers: ctx.authHeader,
      });
      expect(okDel.statusCode).toBe(200);
      expect(okDel.json()).toEqual({ deleted: true });
    } finally {
      await ctx.close();
    }
  });

  it("updates direction visits with contiguous stationOrder, empty first pathPoints, and updated terminal name", async () => {
    const ctx = await createTestContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);
      const stopC = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/stops",
          headers: ctx.authHeader,
          payload: {
            name: "Bến xe Miền Tây",
            address: "Bình Tân",
            lat: 10.741,
            lng: 106.6184,
          },
        })
      ).json();

      const updateVisits = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${seeded.dir0Id}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            {
              stopId: seeded.stopAId,
              pathPoints: "106.6983,10.7721 106.699,10.773",
            },
            {
              stopId: seeded.stopBId,
              pathPoints: "106.6983,10.7721 106.6525,10.7512",
            },
            {
              stopId: stopC.id,
              pathPoints: "106.6525,10.7512 106.6184,10.741",
            },
          ],
        },
      });

      expect(updateVisits.statusCode).toBe(200);
      const detail = updateVisits.json();
      expect(detail.name).toBe("Bến Thành → Bến xe Miền Tây");
      expect(detail.visits.map((v: { stationOrder: number }) => v.stationOrder)).toEqual([
        1, 2, 3,
      ]);
      expect(detail.visits[0].pathPoints).toBe("");
      expect(detail.visits[0].lengthMeters).toBe(0);
      expect(detail.visits[1].lengthMeters).toBeGreaterThan(4000);
      expect(detail.visits[2].lengthMeters).toBeGreaterThan(3000);
    } finally {
      await ctx.close();
    }
  });

  it("ignores broken DRAFT routes on publish, but blocks broken PUBLISHED routes with HTTP 422", async () => {
    const ctx = await createTestContext();
    try {
      await seedMinimalRoute(ctx.db);

      const draftRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routes",
        headers: ctx.authHeader,
        payload: {
          routeNo: "99",
          name: "Tuyến nháp chưa xong",
          type: "Phổ thông - Có trợ giá",
          operator: "",
          fareVnd: 0,
          headwayMin: 0,
          headwayMax: 0,
          startMinutes: 300,
          endMinutes: 1200,
          timeOfTrip: "bad-time",
          status: "DRAFT",
        },
      });
      expect(draftRes.statusCode).toBe(201);
      const draftRoute = draftRes.json();

      const validateOk = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/validate",
        headers: ctx.authHeader,
      });
      expect(validateOk.statusCode).toBe(200);
      expect(validateOk.json().valid).toBe(true);
      expect(validateOk.json().counts).toEqual({
        routes: 1,
        directions: 2,
        stops: 2,
        stopVisits: 4,
      });

      const publishOk = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch", notes: "Only published route exported" },
      });
      expect(publishOk.statusCode).toBe(201);
      expect(publishOk.json().version).toBe("1.0.0");

      const promoteRes = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/routes/${draftRoute.id}`,
        headers: ctx.authHeader,
        payload: { status: "PUBLISHED" },
      });
      expect(promoteRes.statusCode).toBe(200);

      const publishFail = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch" },
      });
      expect(publishFail.statusCode).toBe(422);
      const failBody = publishFail.json();
      expect(failBody.error).toBe("VALIDATION_FAILED");
      expect(failBody.report.valid).toBe(false);
      const errorCodes = failBody.report.errors.map((e: { code: string }) => e.code);
      expect(errorCodes).toContain("EMPTY_OPERATOR");
      expect(errorCodes).toContain("INVALID_FARE");
      expect(errorCodes).toContain("INVALID_HEADWAY");
      expect(errorCodes).toContain("INVALID_TIME_OF_TRIP");
      expect(errorCodes).toContain("INSUFFICIENT_STOPS");
    } finally {
      await ctx.close();
    }
  });

  it("blocks publish with 422 for out-of-bounds coordinates or missing pathPoints and refreshes terminal name on stop rename", async () => {
    const ctx = await createTestContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const renamed = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/stops/${seeded.stopAId}`,
        headers: ctx.authHeader,
        payload: { name: "Ga Bến Thành" },
      });
      expect(renamed.statusCode).toBe(200);

      const dirAfterRename = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/directions/${seeded.dir0Id}`,
        headers: ctx.authHeader,
      });
      expect(dirAfterRename.json().name).toBe("Ga Bến Thành → Chợ Lớn");

      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/stops/${seeded.stopBId}`,
        headers: ctx.authHeader,
        payload: { lat: 21.0285, lng: 105.8542 },
      });
      await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${seeded.dir0Id}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            { stopId: seeded.stopAId, pathPoints: "" },
            { stopId: seeded.stopBId, pathPoints: "" },
          ],
        },
      });

      const publishFail = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/publish",
        headers: ctx.authHeader,
        payload: { bump: "patch" },
      });
      expect(publishFail.statusCode).toBe(422);
      const codes = publishFail
        .json()
        .report.errors.map((e: { code: string }) => e.code);
      expect(codes).toContain("STOP_OUT_OF_BOUNDS");
      expect(codes).toContain("MISSING_PATH_POINTS");
    } finally {
      await ctx.close();
    }
  });

  it("preserves 0-based stationOrder on existing/new directions and uses canonical 'lượt trạm' glossary term in warnings", async () => {
    const ctx = await createTestContext();
    try {
      const seeded = await seedMinimalRoute(ctx.db);

      const newRouteRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routes",
        headers: ctx.authHeader,
        payload: {
          routeNo: "02",
          name: "Tuyến thử nghiệm",
          status: "PUBLISHED",
          operator: "SaigonBus",
          fareVnd: 5000,
          headwayMin: 10,
          headwayMax: 15,
          startMinutes: 300,
          endMinutes: 1200,
          timeOfTrip: "40",
        },
      });
      expect(newRouteRes.statusCode).toBe(201);
      const newRoute = newRouteRes.json();
      const newDir0 = `R${newRoute.id}:0`;

      const firstSave = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${newDir0}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            { stopId: seeded.stopAId, pathPoints: "" },
            { stopId: seeded.stopBId, pathPoints: "106.67,10.76 106.6525,10.7512" },
          ],
        },
      });
      expect(firstSave.statusCode).toBe(200);
      expect(
        firstSave.json().visits.map((v: { stationOrder: number }) => v.stationOrder),
      ).toEqual([0, 1]);

      const secondSave = await ctx.app.inject({
        method: "PUT",
        url: `/api/admin/directions/${newDir0}/visits`,
        headers: ctx.authHeader,
        payload: {
          visits: [
            { stopId: seeded.stopAId, pathPoints: "" },
            { stopId: seeded.stopBId, pathPoints: "106.67,10.76 106.6525,10.7512" },
          ],
        },
      });
      expect(secondSave.statusCode).toBe(200);
      expect(
        secondSave.json().visits.map((v: { stationOrder: number }) => v.stationOrder),
      ).toEqual([0, 1]);

      const valRes = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/releases/validate",
        headers: ctx.authHeader,
      });
      expect(valRes.statusCode).toBe(200);
      const offsetWarning = valRes
        .json()
        .warnings.find((w: { code: string }) => w.code === "PATH_START_OFFSET");
      expect(offsetWarning).toBeDefined();
      expect(offsetWarning.message).toContain("lượt trạm 1");
      expect(offsetWarning.message).not.toContain(" ô ");
    } finally {
      await ctx.close();
    }
  });

  it("escapes SQL LIKE wildcards in stop search and ignores unsafe numeric IDs", async () => {
    const ctx = await createTestContext();
    try {
      const stopPercent = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/stops",
          headers: ctx.authHeader,
          payload: {
            name: "Trạm 100% Xanh",
            address: "Quận 1",
            lat: 10.77,
            lng: 106.69,
          },
        })
      ).json();

      const stopUnderscore = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/stops",
          headers: ctx.authHeader,
          payload: {
            name: "Trạm A_B",
            address: "Quận 2",
            lat: 10.78,
            lng: 106.7,
          },
        })
      ).json();

      const stopBackslash = (
        await ctx.app.inject({
          method: "POST",
          url: "/api/admin/stops",
          headers: ctx.authHeader,
          payload: {
            name: "Trạm C\\D",
            address: "Quận 3",
            lat: 10.79,
            lng: 106.71,
          },
        })
      ).json();

      await ctx.app.inject({
        method: "POST",
        url: "/api/admin/stops",
        headers: ctx.authHeader,
        payload: {
          name: "Trạm Bình Thường",
          address: "Quận 4",
          lat: 10.76,
          lng: 106.68,
        },
      });

      const percentRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${encodeURIComponent("%")}`,
        headers: ctx.authHeader,
      });
      expect(percentRes.statusCode).toBe(200);
      expect(percentRes.json().items.map((s: { id: number }) => s.id)).toEqual([
        stopPercent.id,
      ]);

      const underscoreRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${encodeURIComponent("_")}`,
        headers: ctx.authHeader,
      });
      expect(underscoreRes.statusCode).toBe(200);
      expect(underscoreRes.json().items.map((s: { id: number }) => s.id)).toEqual([
        stopUnderscore.id,
      ]);

      const backslashRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${encodeURIComponent("\\")}`,
        headers: ctx.authHeader,
      });
      expect(backslashRes.statusCode).toBe(200);
      expect(backslashRes.json().items.map((s: { id: number }) => s.id)).toEqual([
        stopBackslash.id,
      ]);

      const validIdRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${stopPercent.id}`,
        headers: ctx.authHeader,
      });
      expect(validIdRes.statusCode).toBe(200);
      expect(validIdRes.json().items[0].id).toBe(stopPercent.id);

      const unsafeBigIntQuery = "9007199254740993";
      const unsafeRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${unsafeBigIntQuery}`,
        headers: ctx.authHeader,
      });
      expect(unsafeRes.statusCode).toBe(200);
      expect(unsafeRes.json().total).toBe(0);

      const infinityNumericQuery = "9".repeat(320);
      const infinityRes = await ctx.app.inject({
        method: "GET",
        url: `/api/admin/stops?q=${infinityNumericQuery}`,
        headers: ctx.authHeader,
      });
      expect(infinityRes.statusCode).toBe(200);
      expect(infinityRes.json().total).toBe(0);
    } finally {
      await ctx.close();
    }
  });

  it("emits MISSING_STOP validation error when a visit references an absent stop", async () => {
    const ctx = await createTestContext();
    try {
      const validationService = new ValidationService(ctx.db);
      const report = validationService.validateDataset({
        routes: [
          {
            id: 1,
            route_no: "01",
            name: "Bến Thành - Chợ Lớn",
            type: "Phổ thông - Có trợ giá",
            operator: "SaigonBus",
            fare_vnd: 5000,
            headway_min: 10,
            headway_max: 15,
            start_minutes: 300,
            end_minutes: 1200,
            time_of_trip: "45",
            total_trip: "100",
            timetable_in: "",
            timetable_out: "",
          },
        ],
        directions: [
          { id: "R1:0", route_id: 1, direction: 0, name: "A → B" },
          { id: "R1:1", route_id: 1, direction: 1, name: "B → A" },
        ],
        visits: [
          { direction_id: "R1:0", station_order: 0, stop_id: 10, path_points: "" },
          {
            direction_id: "R1:0",
            station_order: 1,
            stop_id: 999,
            path_points: "106.6983,10.7721 106.6525,10.7512",
          },
          { direction_id: "R1:1", station_order: 0, stop_id: 10, path_points: "" },
          {
            direction_id: "R1:1",
            station_order: 1,
            stop_id: 10,
            path_points: "106.6983,10.7721 106.6525,10.7512",
          },
        ],
        stops: [
          {
            id: 10,
            name: "Bến Thành",
            address: "Quận 1",
            lat: 10.7721,
            lng: 106.6983,
            search_key: "ben thanh quan 1",
          },
        ],
      });

      expect(report.valid).toBe(false);
      expect(report.errors).toContainEqual(
        expect.objectContaining({
          code: "MISSING_STOP",
          routeId: 1,
          directionId: "R1:0",
          stopId: 999,
          stationOrder: 1,
        }),
      );
    } finally {
      await ctx.close();
    }
  });
});
