import { test } from "node:test";
import assert from "node:assert/strict";
import { ticketRows, paginate } from "../src/table.ts";
const make = (n, status = "BOOKING_SUCCESS", price = n) => ({
  orderId: `order-${n}`,
  status,
  createdAt: new Date(Date.UTC(2026, 0, n)).toISOString(),
  items: [
    {
      ticketId: `ticket-${n}`,
      tripId: n,
      carriageId: 1,
      carriageSeatId: n,
      ticketTypeName: n % 2 ? "Эконом" : "Бизнес",
      ticketTypeCode: "ECONOMY",
      price,
      currencyCode: "RUB",
    },
  ],
});
const data = Array.from({ length: 127 }, (_, i) =>
  make(i + 1, i % 2 ? "FAILED" : "BOOKING_SUCCESS"),
);
test("filter searches all records beyond the first API and UI pages", () => {
  assert.equal(ticketRows(data, "ticket-127", "", "date", "desc").length, 1);
  assert.equal(
    ticketRows(data, "ticket-127", "FAILED", "date", "desc").length,
    0,
  );
  assert.equal(ticketRows(data, "  БИЗНЕС  ", "", "date", "asc").length, 63);
  assert.equal(
    ticketRows(data, "<script>".repeat(10000), "", "date", "asc").length,
    0,
  );
});
test("dates and numeric values sort in both directions", () => {
  for (const key of ["date", "price", "trip", "seat"]) {
    assert.equal(ticketRows(data, "", "", key, "asc")[0].item.tripId, 1, key);
    assert.equal(
      ticketRows(data, "", "", key, "desc")[0].item.tripId,
      127,
      key,
    );
  }
  assert.deepEqual(
    ticketRows(
      [make(1, "FAILED", 100), make(2, "FAILED", 9), make(3, "FAILED", 20)],
      "",
      "",
      "price",
      "asc",
    ).map((r) => r.item.price),
    [9, 20, 100],
  );
});
test("class and status sort by displayed Russian text", () => {
  assert.equal(
    ticketRows(data, "", "", "class", "asc")[0].item.ticketTypeName,
    "Бизнес",
  );
  assert.equal(
    ticketRows(data, "", "", "status", "asc")[0].order.status,
    "FAILED",
  );
});
test("filter, sort, then paginate; no rows lost or repeated", () => {
  const rows = ticketRows(data, "", "BOOKING_SUCCESS", "price", "asc");
  const pages = Array.from(
    { length: Math.ceil(rows.length / 5) },
    (_, i) => paginate(rows, i, 5).items,
  ).flat();
  assert.deepEqual(pages, rows);
  assert.equal(new Set(pages.map((r) => r.item.ticketId)).size, rows.length);
});
test("pagination clamps after filtering or removing rows and handles empty data", () => {
  assert.deepEqual(paginate([], 999, 10), {
    items: [],
    page: 0,
    totalPages: 1,
    total: 0,
  });
  assert.equal(paginate([1, 2, 3], 99, 2).page, 1);
  assert.deepEqual(paginate([1, 2, 3], -1, 2).items, [1, 2]);
  assert.equal(paginate([1], 0, 0).totalPages, 1);
  assert.equal(paginate([1], NaN, 10).page, 0);
});
test("stable ordering when values tie", () => {
  const orders = [
    make(3, "FAILED", 10),
    make(1, "FAILED", 10),
    make(2, "FAILED", 10),
  ];
  assert.deepEqual(
    ticketRows(orders, "", "", "price", "asc").map((r) => r.order.orderId),
    ["order-1", "order-2", "order-3"],
  );
});

test("all API pages are loaded before filters and pagination", async () => {
  const { loadOrders } = await import("../src/orders.ts");
  const calls = [];
  const all = Array.from({ length: 527 }, (_, i) => make(i + 1));
  const loaded = await loadOrders(async (page, size) => {
    calls.push([page, size]);
    return {
      orders: all.slice(page * size, (page + 1) * size),
      page,
      size,
      totalElements: all.length,
      totalPages: Math.ceil(all.length / size),
    };
  });
  assert.equal(loaded.length, 527);
  assert.deepEqual(
    calls.map(([p]) => p).sort((a, b) => a - b),
    [0, 1, 2, 3, 4, 5],
  );
  assert.equal(ticketRows(loaded, "ticket-527", "", "date", "asc").length, 1);
});
test("a failed API page fails the whole load rather than silently hiding tickets", async () => {
  const { loadOrders } = await import("../src/orders.ts");
  await assert.rejects(
    loadOrders(async (page) => {
      if (page === 1) throw new Error("offline");
      return { orders: [make(1)], totalPages: 2 };
    }),
    /offline/,
  );
});

test("each data column supports its own filter", () => {
  const rows = [
    make(1, "FAILED", 100),
    make(2, "BOOKING_SUCCESS", 150),
    make(3, "FAILED", 200),
  ];
  const filter = (filters) =>
    ticketRows(rows, "", "", "date", "asc", filters).map(
      (row) => row.item.tripId,
    );
  assert.deepEqual(filter({ ticket: "ticket-2" }), [2]);
  assert.deepEqual(filter({ trip: "2" }), [2]);
  assert.deepEqual(filter({ carriage: "1", seat: "3" }), [3]);
  assert.deepEqual(filter({ class: "Бизнес" }), [2]);
  assert.deepEqual(
    filter({ dateFrom: "2026-01-02", dateTo: "2026-01-02" }),
    [2],
  );
  assert.deepEqual(filter({ priceFrom: "150,00", priceTo: "200" }), [2, 3]);
  assert.deepEqual(filter({ currency: "EUR" }), []);
  assert.deepEqual(filter({ status: "FAILED" }), [1, 3]);
  assert.deepEqual(
    filter({
      ticket: "2",
      trip: "2",
      carriage: "1",
      seat: "2",
      class: "Бизнес",
      dateFrom: "2026-01-02",
      dateTo: "2026-01-02",
      priceFrom: "150",
      priceTo: "150",
      currency: "RUB",
      status: "BOOKING_SUCCESS",
    }),
    [2],
  );
});
test("invalid numeric, amount and reversed range filters have visible errors and no results", async () => {
  const { columnErrors } = await import("../src/table.ts");
  for (const filters of [
    { trip: "abc" },
    { seat: "-1" },
    { carriage: "99999999999999999999" },
    { priceFrom: "-2" },
    { priceTo: "1e99" },
    { priceFrom: "10", priceTo: "1" },
    { dateFrom: "2026-02-30" },
    { dateFrom: "2026-02-01", dateTo: "2026-01-01" },
  ]) {
    assert.ok(Object.keys(columnErrors(filters)).length);
    assert.equal(ticketRows(data, "", "", "date", "asc", filters).length, 0);
  }
  assert.deepEqual(
    columnErrors({ priceFrom: "0", priceTo: "999999999999,99", trip: "0001" }),
    {},
  );
});
test("date filters use Moscow calendar boundaries and include both endpoints", () => {
  const order = make(1);
  order.createdAt = "2026-01-01T22:30:00Z";
  assert.equal(
    ticketRows([order], "", "", "date", "asc", {
      dateFrom: "2026-01-02",
      dateTo: "2026-01-02",
    }).length,
    1,
  );
  assert.equal(
    ticketRows([order], "", "", "date", "asc", { dateTo: "2026-01-01" }).length,
    0,
  );
});

test("ten thousand rows retain correct ranges, sorting and final page", () => {
  const all = Array.from({ length: 10000 }, (_, i) => ({
    ...make(i + 1, "BOOKING_SUCCESS", i % 1000),
    createdAt: "2026-11-16T10:00:00Z",
  }));
  const rows = ticketRows(all, "", "", "price", "asc", {
    dateFrom: "2026-11-16",
    dateTo: "2026-11-16",
    priceFrom: "100",
    priceTo: "200",
  });
  assert.equal(rows.length, 1010);
  assert.equal(rows[0].item.price, 100);
  assert.equal(rows.at(-1).item.price, 200);
  const last = paginate(rows, 999, 25);
  assert.equal(last.page, 40);
  assert.equal(last.items.length, 10);
});
