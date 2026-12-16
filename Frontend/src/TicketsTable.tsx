import { useMemo, useState } from "react";
import type { Order } from "./api";
import {
  paginate,
  ticketRows,
  statusLabel,
  columnErrors,
  type ColumnFilters,
  type SortDirection,
  type SortKey,
} from "./table";
const short = (id: string) => `${id.slice(0, 8)}…${id.slice(-4)}`;
export function TicketsTable({
  orders,
  loading,
  error,
  onRefresh,
  onOpenOrder,
}: {
  orders: Order[];
  loading: boolean;
  error: string | null;
  onRefresh: () => void;
  onOpenOrder: (order: Order) => void;
}) {
  const [showFilters, setShowFilters] = useState(false);
  const [query, setQuery] = useState("");
  const [filters, setFilters] = useState<ColumnFilters>({});
  const errors = columnErrors(filters);
  const hasFilters = Object.values(filters).some(Boolean);
  const filterCount = Object.values(filters).filter(Boolean).length;
  const classes = [
    ...new Set([
      ...orders.flatMap((order) =>
        order.items.map(
          (item) => item.ticketTypeName || item.ticketTypeCode || "",
        ),
      ),
      filters.class || "",
    ]),
  ]
    .filter(Boolean)
    .sort();
  const currencies = [
    ...new Set(
      orders.flatMap((order) => order.items.map((item) => item.currencyCode)),
    ),
  ].sort();
  function updateFilter(key: keyof ColumnFilters, value: string) {
    setFilters((current) => ({ ...current, [key]: value }));
    setPage(0);
  }
  const [sort, setSort] = useState<SortKey>("date");
  const [direction, setDirection] = useState<SortDirection>("desc");
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const filtered = useMemo(
    () => ticketRows(orders, query, "", sort, direction, filters),
    [orders, query, filters, sort, direction],
  );
  const result = paginate(filtered, page, pageSize);
  function changeSort(key: SortKey) {
    setSort(key);
    setDirection(sort === key && direction === "asc" ? "desc" : "asc");
    setPage(0);
  }
  const heading = (label: string, key: SortKey) => (
    <th
      aria-sort={
        sort === key
          ? direction === "asc"
            ? "ascending"
            : "descending"
          : "none"
      }
    >
      <button className="sort-button" onClick={() => changeSort(key)}>
        {label}
        <span aria-hidden="true">
          {sort === key ? (direction === "asc" ? " ↑" : " ↓") : " ↕"}
        </span>
      </button>
    </th>
  );
  const filterError = (key: keyof ColumnFilters) =>
    errors[key] && (
      <span id={`filter-${key}-error`} className="field-error" role="alert">
        {errors[key]}
      </span>
    );
  const numericFilter = (
    key: "trip" | "carriage" | "seat",
    label: string,
    placeholder: string,
  ) => (
    <>
      <input
        aria-label={label}
        aria-invalid={Boolean(errors[key])}
        aria-describedby={`filter-${key}-error`}
        inputMode="numeric"
        maxLength={16}
        placeholder={placeholder}
        value={filters[key] || ""}
        onChange={(e) => updateFilter(key, e.target.value)}
      />
      {filterError(key)}
    </>
  );
  const dateFilter = (key: "dateFrom" | "dateTo", label: string) => (
    <>
      <label className="filter-date">
        <span>{key === "dateFrom" ? "От" : "До"}</span>
        <input
          aria-label={label}
          aria-invalid={Boolean(errors[key])}
          aria-describedby={`filter-${key}-error`}
          type="date"
          value={filters[key] || ""}
          onChange={(e) => updateFilter(key, e.target.value)}
        />
      </label>
      {filterError(key)}
    </>
  );
  const priceFilter = (
    key: "priceFrom" | "priceTo",
    label: string,
    placeholder: string,
  ) => (
    <>
      <input
        aria-label={label}
        aria-invalid={Boolean(errors[key])}
        aria-describedby={`filter-${key}-error`}
        inputMode="decimal"
        maxLength={16}
        placeholder={placeholder}
        value={filters[key] || ""}
        onChange={(e) => updateFilter(key, e.target.value)}
      />
      {filterError(key)}
    </>
  );
  return (
    <>
      <section className="toolbar">
        <label className="search-box">
          <input
            aria-label="Поиск билетов"
            maxLength={200}
            value={query}
            onChange={(e) => {
              setQuery(e.target.value);
              setPage(0);
            }}
            placeholder="Номер билета, рейс или класс"
          />
        </label>
        <button
          className="secondary-button"
          aria-expanded={showFilters}
          aria-controls="column-filters"
          onClick={() => setShowFilters((value) => !value)}
        >
          Фильтры{filterCount > 0 ? ` · ${filterCount}` : ""}
        </button>
        <button
          className="secondary-button"
          onClick={onRefresh}
          disabled={loading}
        >
          Обновить
        </button>
        {(query || hasFilters) && (
          <button
            className="text-action"
            onClick={() => {
              setQuery("");
              setFilters({});
              setPage(0);
            }}
          >
            Сбросить
          </button>
        )}
      </section>
      <section className="table-card" aria-busy={loading}>
        {error ? (
          <div className="empty-state" role="alert">
            <h3>Не удалось загрузить билеты</h3>
            <p>{error}</p>
            <button className="secondary-button" onClick={onRefresh}>
              Повторить
            </button>
          </div>
        ) : loading && !orders.length ? (
          <div className="loading-state">Загружаем билеты…</div>
        ) : !orders.length ? (
          <div className="empty-state">
            <h3>
              {query || hasFilters ? "Ничего не найдено" : "Билетов пока нет"}
            </h3>
            <p>
              {query || hasFilters
                ? "Измените условия поиска или сбросьте фильтры."
                : "Выберите направление и дату поездки."}
            </p>
          </div>
        ) : (
          <div className="table-scroll">
            <table className="ticket-table">
              <caption className="sr-only">Ваши билеты</caption>
              <thead>
                <tr>
                  {heading("Билет", "ticket")}
                  {heading("Рейс", "trip")}
                  {heading("Место", "seat")}
                  {heading("Класс", "class")}
                  {heading("Дата заказа", "date")}
                  {heading("Стоимость", "price")}
                  {heading("Статус", "status")}
                  <th>
                    <span className="sr-only">Действия</span>
                  </th>
                </tr>
                {showFilters && (
                  <tr className="table-filters" id="column-filters">
                    <th>
                      <input
                        aria-label="Фильтр по билету"
                        placeholder="Номер билета"
                        maxLength={200}
                        value={filters.ticket || ""}
                        onChange={(e) => updateFilter("ticket", e.target.value)}
                      />
                    </th>
                    <th>{numericFilter("trip", "Фильтр по рейсу", "Рейс")}</th>
                    <th>
                      {numericFilter("carriage", "Фильтр по вагону", "Вагон")}
                      {numericFilter("seat", "Фильтр по месту", "Место")}
                    </th>
                    <th>
                      <select
                        aria-label="Фильтр по классу"
                        value={filters.class || ""}
                        onChange={(e) => updateFilter("class", e.target.value)}
                      >
                        <option value="">Все классы</option>
                        {classes.map((name) => (
                          <option key={name}>{name}</option>
                        ))}
                      </select>
                    </th>
                    <th>
                      {dateFilter("dateFrom", "Дата заказа от")}
                      {dateFilter("dateTo", "Дата заказа до")}
                    </th>
                    <th>
                      {priceFilter("priceFrom", "Стоимость от", "От")}
                      {priceFilter("priceTo", "Стоимость до", "До")}
                      <select
                        aria-label="Валюта стоимости"
                        value={filters.currency || ""}
                        onChange={(e) =>
                          updateFilter("currency", e.target.value)
                        }
                      >
                        <option value="">Любая валюта</option>
                        {currencies.map((code) => (
                          <option key={code}>{code}</option>
                        ))}
                      </select>
                    </th>
                    <th>
                      <select
                        aria-label="Фильтр по статусу"
                        value={filters.status || ""}
                        onChange={(e) => updateFilter("status", e.target.value)}
                      >
                        <option value="">Все статусы</option>
                        <option value="CREATED">Создан</option>
                        <option value="IN_PROGRESS">Оформляется</option>
                        <option value="BOOKING_SUCCESS">Оплачен</option>
                        <option value="FAILED">Не оформлен</option>
                        <option value="CANCELLING">Отменяется</option>
                      </select>
                    </th>
                    <th />
                  </tr>
                )}
              </thead>
              <tbody>
                {!filtered.length && (
                  <tr>
                    <td colSpan={8}>
                      <div className="empty-state">
                        <h3>Ничего не найдено</h3>
                        <p>
                          {Object.keys(errors).length
                            ? "Исправьте значения в фильтрах."
                            : "Измените условия поиска или сбросьте фильтры."}
                        </p>
                      </div>
                    </td>
                  </tr>
                )}
                {result.items.map(({ order, item }) => (
                  <tr key={`${order.orderId}-${item.ticketId}`}>
                    <td title={item.ticketId}>{short(item.ticketId)}</td>
                    <td>{item.tripId ?? "—"}</td>
                    <td>
                      Вагон {item.carriageId ?? "—"}
                      <span className="table-subtext">
                        Место {item.carriageSeatId ?? "—"}
                      </span>
                    </td>
                    <td>{item.ticketTypeName || item.ticketTypeCode || "—"}</td>
                    <td>
                      {new Intl.DateTimeFormat("ru-RU", {
                        timeZone: "Europe/Moscow",
                        dateStyle: "short",
                        timeStyle: "short",
                      }).format(new Date(order.createdAt))}
                    </td>
                    <td className="price-cell">
                      {new Intl.NumberFormat("ru-RU", {
                        style: "currency",
                        currency: item.currencyCode,
                      }).format(item.price)}
                    </td>
                    <td>
                      <span
                        className={`status ${order.status === "BOOKING_SUCCESS" || order.status === "SUCCESS" ? "status--good" : order.status === "FAILED" ? "status--bad" : "status--pending"}`}
                      >
                        {statusLabel(order.status)}
                      </span>
                    </td>
                    <td>
                      <button
                        className="table-action"
                        onClick={() => onOpenOrder(order)}
                      >
                        Открыть заказ
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
      <div className="table-footer">
        <span role="status">
          Найдено: {result.total}
          {result.total > 0 &&
            ` · ${result.page * pageSize + 1}–${Math.min((result.page + 1) * pageSize, result.total)}`}
        </span>
        <label className="page-size">
          На странице{" "}
          <select
            aria-label="Билетов на странице"
            value={pageSize}
            onChange={(e) => {
              setPageSize(Number(e.target.value));
              setPage(0);
            }}
          >
            {[5, 10, 25, 50].map((n) => (
              <option key={n}>{n}</option>
            ))}
          </select>
        </label>
        <nav className="pagination" aria-label="Страницы билетов">
          <button
            className="page-button"
            disabled={result.page === 0 || loading}
            onClick={() => setPage(result.page - 1)}
          >
            Назад
          </button>
          <span>
            {result.page + 1} / {result.totalPages}
          </span>
          <button
            className="page-button"
            disabled={result.page + 1 >= result.totalPages || loading}
            onClick={() => setPage(result.page + 1)}
          >
            Вперёд
          </button>
        </nav>
      </div>
    </>
  );
}
