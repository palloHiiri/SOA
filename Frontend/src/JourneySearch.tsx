import { journeyError } from "./validation";
import { useEffect, useState, type FormEvent } from "react";
import {
  api,
  type Journey,
  type Station,
  type Ticket,
  type Trip,
  type Route,
} from "./api";

const today = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
};
const time = (value: string) =>
  new Intl.DateTimeFormat("ru-RU", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Moscow",
  }).format(new Date(value));
const message = (error: unknown) =>
  error instanceof Error ? error.message : "Не удалось загрузить данные";

export function JourneySearch({
  onSelect,
}: {
  onSelect: (tickets: Ticket[], trip?: Trip) => void;
}) {
  const [stations, setStations] = useState<Station[]>([]);
  const [origin, setOrigin] = useState("");
  const [destination, setDestination] = useState("");
  const [date, setDate] = useState(today);
  const [journeys, setJourneys] = useState<Journey[]>([]);
  const [loading, setLoading] = useState(false);
  const [searched, setSearched] = useState(false);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    let active = true;
    api
      .stations()
      .then((items) => {
        if (active) {
          setStations(items);
          setError("");
        }
      })
      .catch((err) => {
        if (active) setError(message(err));
      });
    return () => {
      active = false;
    };
  }, [retry]);
  async function search(event: FormEvent) {
    event.preventDefault();
    const validation = journeyError(origin, destination, date, today());
    if (validation) {
      setError(validation);
      return;
    }
    setLoading(true);
    setError("");
    setJourneys([]);
    onSelect([]);
    setSearched(false);
    try {
      setJourneys(await api.search(origin, destination, date));
      setSearched(true);
    } catch (err) {
      setError(message(err));
    } finally {
      setLoading(false);
    }
  }
  const stationName = (id: number) =>
    stations.find((s) => s.id === id)?.name || "Станция";
  return (
    <section className="journey-search">
      <form
        className="journey-form"
        noValidate
        onSubmit={(event) => void search(event)}
      >
        <label className="field">
          <span>Откуда</span>
          <select
            required
            value={origin}
            disabled={loading}
            onChange={(e) => {
              setOrigin(e.target.value);
              setJourneys([]);
              setSearched(false);
              onSelect([]);
            }}
          >
            <option value="">Станция отправления</option>
            {stations.map((s) => (
              <option key={s.id} value={s.id}>
                {s.city} · {s.name}
              </option>
            ))}
          </select>
        </label>
        <button
          className="swap-button"
          type="button"
          aria-label="Поменять станции местами"
          disabled={loading}
          onClick={() => {
            setOrigin(destination);
            setDestination(origin);
            setJourneys([]);
            setSearched(false);
            onSelect([]);
          }}
        >
          ⇄
        </button>
        <label className="field">
          <span>Куда</span>
          <select
            required
            value={destination}
            disabled={loading}
            onChange={(e) => {
              setDestination(e.target.value);
              setJourneys([]);
              setSearched(false);
              onSelect([]);
            }}
          >
            <option value="">Станция прибытия</option>
            {stations
              .filter((s) => String(s.id) !== origin)
              .map((s) => (
                <option key={s.id} value={s.id}>
                  {s.city} · {s.name}
                </option>
              ))}
          </select>
        </label>
        <label className="field">
          <span>Дата отправления</span>
          <input
            required
            type="date"
            min={today()}
            value={date}
            disabled={loading}
            onChange={(e) => {
              setDate(e.target.value);
              setJourneys([]);
              setSearched(false);
              onSelect([]);
            }}
          />
        </label>
        <button
          className="primary-button"
          disabled={loading || !stations.length}
        >
          {loading ? "Ищем…" : "Найти рейсы"}
        </button>
      </form>
      <p className="field-hint">Время указано по Москве.</p>
      {error && (
        <div className="inline-error" role="alert">
          {error}{" "}
          {!stations.length && (
            <button
              className="secondary-button small"
              onClick={() => setRetry((x) => x + 1)}
            >
              Обновить станции
            </button>
          )}
        </div>
      )}
      {searched && journeys.length === 0 && (
        <div className="empty-state">
          <h3>Рейсов пока нет</h3>
          <p>На эту дату рейсов нет. Попробуйте другую дату или направление.</p>
        </div>
      )}
      <div className="journey-results">
        {journeys.map(({ trip, tickets }) => (
          <article className="journey-card" key={trip.id}>
            <div className="journey-heading">
              <span className="eyebrow">РЕЙС № {trip.id}</span>
              <span className="status">{tickets.length} мест в составе</span>
            </div>
            <div className="journey-times">
              <div>
                <strong>{time(trip.departure)}</strong>
                <span>{stationName(Number(origin))}</span>
              </div>
              <span className="journey-line">→</span>
              <div>
                <strong>{time(trip.arrival)}</strong>
                <span>{stationName(Number(destination))}</span>
              </div>
            </div>
            <div className="journey-bottom">
              <button
                className="secondary-button"
                disabled={loading}
                onClick={() => onSelect(tickets, trip)}
              >
                Выбрать места
              </button>
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}

export function RoutesPage() {
  const [routes, setRoutes] = useState<Route[]>([]);
  const [stations, setStations] = useState<Station[]>([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    let active = true;
    Promise.all([api.routes(), api.stations()])
      .then(([r, s]) => {
        if (active) {
          setRoutes(r);
          setStations(s);
          setError("");
        }
      })
      .catch((e) => {
        if (active) setError(message(e));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [retry]);
  const name = (id: number) =>
    stations.find((s) => s.id === id)?.name || `Станция ${id}`;
  return (
    <section className="route-grid">
      {loading ? (
        <div className="loading-state">Загружаем маршруты…</div>
      ) : error ? (
        <div className="inline-error">
          {error}{" "}
          <button
            className="secondary-button"
            onClick={() => {
              setLoading(true);
              setRetry((x) => x + 1);
            }}
          >
            Повторить
          </button>
        </div>
      ) : routes.length ? (
        routes.map((r) => (
          <article className="journey-card" key={r.id}>
            <span className="eyebrow">МАРШРУТ № {r.id}</span>
            <h2>{r.name}</h2>
            <div className="route-stations">
              <strong>{name(r.originId)}</strong>
              <span>→</span>
              <strong>{name(r.destinationId)}</strong>
            </div>
          </article>
        ))
      ) : (
        <div className="empty-state">
          <h3>Маршруты ещё не добавлены</h3>
          <p>Попробуйте зайти позже.</p>
        </div>
      )}
    </section>
  );
}
