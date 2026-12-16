import { validDate } from "./validation.ts";
import type { Order, OrderItem } from "./api";
export type TicketRow = { order: Order; item: OrderItem };
export type SortKey =
  "ticket" | "date" | "price" | "trip" | "seat" | "class" | "status";
export type SortDirection = "asc" | "desc";
export type ColumnFilters = Partial<
  Record<
    | "ticket"
    | "trip"
    | "carriage"
    | "seat"
    | "class"
    | "dateFrom"
    | "dateTo"
    | "priceFrom"
    | "priceTo"
    | "currency"
    | "status",
    string
  >
>;
const fold = (value: string) => value.trim().toLocaleLowerCase("ru");
const amount = (value: string) => Number(value.replace(",", "."));
export function columnErrors(filters: ColumnFilters): ColumnFilters {
  const errors: ColumnFilters = {};
  for (const key of ["trip", "carriage", "seat"] as const) {
    const value = filters[key]?.trim();
    if (
      value &&
      (!/^\d+$/.test(value) ||
        !Number.isSafeInteger(Number(value)) ||
        Number(value) < 1)
    )
      errors[key] = "Введите целое положительное число.";
  }
  for (const key of ["priceFrom", "priceTo"] as const) {
    const value = filters[key]?.trim();
    if (
      value &&
      (!/^\d{1,12}(?:[.,]\d{0,2})?$/.test(value) ||
        !Number.isFinite(amount(value)))
    )
      errors[key] = "Введите сумму от 0 до 999 999 999 999,99.";
  }
  for (const key of ["dateFrom", "dateTo"] as const)
    if (filters[key] && !validDate(filters[key]!))
      errors[key] = "Введите существующую дату.";
  if (
    !errors.priceFrom &&
    !errors.priceTo &&
    filters.priceFrom &&
    filters.priceTo &&
    amount(filters.priceFrom) > amount(filters.priceTo)
  )
    errors.priceTo = "Сумма «до» должна быть не меньше суммы «от».";
  if (
    !errors.dateFrom &&
    !errors.dateTo &&
    filters.dateFrom &&
    filters.dateTo &&
    filters.dateFrom > filters.dateTo
  )
    errors.dateTo = "Дата «до» должна быть не раньше даты «от».";
  return errors;
}
const moscowFormatter = new Intl.DateTimeFormat("en", {
  timeZone: "Europe/Moscow",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});
const moscowDate = (date: string) => {
  const parts = moscowFormatter.formatToParts(new Date(date));
  const part = (type: string) => parts.find((p) => p.type === type)?.value;
  return `${part("year")}-${part("month")}-${part("day")}`;
};
export function matchesColumns(
  { order, item }: TicketRow,
  filters: ColumnFilters,
): boolean {
  const status = filters.status;
  if (
    status &&
    order.status !== status &&
    !(status === "BOOKING_SUCCESS" && order.status === "SUCCESS")
  )
    return false;
  if (filters.ticket && !fold(item.ticketId).includes(fold(filters.ticket)))
    return false;
  for (const [filter, value] of [
    [filters.trip, item.tripId],
    [filters.carriage, item.carriageId],
    [filters.seat, item.carriageSeatId],
  ] as const)
    if (filter?.trim() && Number(filter) !== value) return false;
  if (
    filters.class &&
    !fold(item.ticketTypeName || item.ticketTypeCode || "").includes(
      fold(filters.class),
    )
  )
    return false;
  if (filters.currency && item.currencyCode !== filters.currency) return false;
  if (filters.priceFrom?.trim() && item.price < amount(filters.priceFrom))
    return false;
  if (filters.priceTo?.trim() && item.price > amount(filters.priceTo))
    return false;
  if (filters.dateFrom || filters.dateTo) {
    const date = moscowDate(order.createdAt);
    if (filters.dateFrom && date < filters.dateFrom) return false;
    if (filters.dateTo && date > filters.dateTo) return false;
  }
  return true;
}
export const statusLabel = (status: string): string =>
  (
    ({
      CREATED: "Создан",
      IN_PROGRESS: "Оформляется",
      BOOKING_SUCCESS: "Оплачен",
      SUCCESS: "Оплачен",
      FAILED: "Не оформлен",
      CANCELLING: "Отменяется",
    }) as Record<string, string>
  )[status] || status;
const collator = new Intl.Collator("ru", {
  numeric: true,
  sensitivity: "base",
});
export function ticketRows(
  orders: Order[],
  query: string,
  status: string,
  key: SortKey,
  direction: SortDirection,
  filters: ColumnFilters = {},
): TicketRow[] {
  if (Object.keys(columnErrors(filters)).length) return [];
  const search = query.trim().toLocaleLowerCase("ru");
  const value = ({ order, item }: TicketRow): string | number => {
    switch (key) {
      case "ticket":
        return item.ticketId;
      case "date":
        return Date.parse(order.createdAt) || 0;
      case "price":
        return item.price;
      case "trip":
        return item.tripId ?? -1;
      case "seat":
        return (item.carriageId ?? 0) * 1000 + (item.carriageSeatId ?? 0);
      case "class":
        return item.ticketTypeName || item.ticketTypeCode || "";
      case "status":
        return statusLabel(order.status);
    }
  };
  return orders
    .flatMap((order) => order.items.map((item) => ({ order, item })))
    .filter(
      ({ order, item }) =>
        (!status || order.status === status) &&
        (!search ||
          `${item.ticketId} ${order.orderId} ${item.tripId ?? ""} ${item.carriageId ?? ""} ${item.carriageSeatId ?? ""} ${item.ticketTypeName ?? ""} ${item.ticketTypeCode ?? ""}`
            .toLocaleLowerCase("ru")
            .includes(search)),
    )
    .filter((row) => matchesColumns(row, filters))
    .sort((a, b) => {
      let result: number;
      if (key === "price")
        result =
          collator.compare(a.item.currencyCode, b.item.currencyCode) ||
          a.item.price - b.item.price;
      else {
        const av = value(a),
          bv = value(b);
        result =
          typeof av === "number" && typeof bv === "number"
            ? av - bv
            : collator.compare(String(av), String(bv));
      }
      return result
        ? result * (direction === "asc" ? 1 : -1)
        : collator.compare(
            `${a.order.orderId}-${a.item.ticketId}`,
            `${b.order.orderId}-${b.item.ticketId}`,
          );
    });
}
export function paginate<T>(
  items: T[],
  requestedPage: number,
  pageSize: number,
) {
  const size =
    Number.isFinite(pageSize) && pageSize > 0
      ? Math.max(1, Math.floor(pageSize))
      : 10;
  const totalPages = Math.max(1, Math.ceil(items.length / size));
  const page = Math.min(
    Math.max(0, Number.isFinite(requestedPage) ? Math.floor(requestedPage) : 0),
    totalPages - 1,
  );
  return {
    items: items.slice(page * size, (page + 1) * size),
    page,
    totalPages,
    total: items.length,
  };
}
