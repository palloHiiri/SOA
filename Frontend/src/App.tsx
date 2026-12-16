import { loadOrders } from "./orders";
import { fieldLabel } from "./errors";
import { TicketsTable } from "./TicketsTable";
import { passengerErrors, phoneError } from "./validation";
import { JourneySearch, RoutesPage } from "./JourneySearch";
import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type FormEvent,
  type ReactNode,
} from "react";
import {
  ApiError,
  api,
  type AvailabilityResult,
  type BenefitType,
  type CartItem,
  type ClientProfile,
  type DocumentType,
  type Order,
  type OrderItem,
  type Passenger,
  type PaymentSession,
  type Ticket,
  type Trip,
  type TicketPrice,
} from "./api";

type AuthState = "loading" | "guest" | "ready" | "error";
type Tab = "tickets" | "schedule" | "routes" | "profile";
type PassengerDraft = {
  id?: number;
  firstName: string;
  lastName: string;
  hasNoPatronymic: boolean;
  patronymic: string;
  dateOfBirth: string;
  benefitId: string;
  documentTypeId: string;
  documentData: Record<string, string>;
};

type Notice = { kind: "success" | "error" | "info"; text: string };

const emptyPassenger: PassengerDraft = {
  firstName: "",
  lastName: "",
  hasNoPatronymic: false,
  patronymic: "",
  dateOfBirth: "",
  benefitId: "",
  documentTypeId: "",
  documentData: {},
};

function uid() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function money(amount: number, currency = "RUB") {
  return new Intl.NumberFormat("ru-RU", {
    style: "currency",
    currency,
    maximumFractionDigits: 2,
  }).format(amount);
}

function dateTime(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("ru-RU", {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(date);
}

function localToday() {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, "0");
  const day = String(now.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function shortId(value: string) {
  return value.length > 16 ? `${value.slice(0, 8)}…${value.slice(-5)}` : value;
}

function orderStatus(status: string) {
  const map: Record<string, string> = {
    CREATED: "Создан",
    IN_PROGRESS: "Оформляется",
    CANCELLING: "Отменяется",
    BOOKING_SUCCESS: "Оплачен",
    SUCCESS: "Оплачен",
    FAILED: "Не оформлен",
  };
  return map[status] || status;
}

function fulfillmentStatus(status: string) {
  const map: Record<string, string> = {
    PENDING: "Ожидает формирования",
    GENERATING: "Формируются документы",
    GENERATED: "Документы сформированы",
    DELIVERING: "Передача документов",
    COMPLETED: "Завершено",
    FAILED: "Ошибка формирования",
  };
  return map[status] || status;
}

function statusClass(status: string) {
  if (
    ["SUCCESS", "BOOKING_SUCCESS", "COMPLETED", "FREE", "PAID"].includes(status)
  )
    return "status status--good";
  if (
    [
      "OPEN",
      "IN_PROGRESS",
      "CREATED",
      "GENERATING",
      "GENERATED",
      "DELIVERING",
    ].includes(status)
  )
    return "status status--pending";
  if (["FAILED", "CANCELLED", "REFUNDED", "EXPIRED", "BOOKED"].includes(status))
    return "status status--bad";
  return "status";
}

function errorText(error: unknown) {
  if (error instanceof ApiError) {
    if (error.fieldErrors?.length)
      return `${error.message}: ${error.fieldErrors.map((item) => `${fieldLabel(item.field)} — ${item.message}`).join("; ")}`;
    return error.message;
  }
  return error instanceof Error
    ? error.message
    : "Не удалось выполнить запрос. Попробуйте ещё раз.";
}

function Header({
  tab,
  setTab,
  auth,
  cartCount,
  onLogin,
  onLogout,
  onCart,
}: {
  tab: Tab;
  setTab: (tab: Tab) => void;
  auth: AuthState;
  cartCount: number;
  onLogin: () => void;
  onLogout: () => void;
  onCart: () => void;
}) {
  const nav: { id: Tab; label: string }[] = [
    { id: "tickets", label: "Билеты" },
    { id: "schedule", label: "Расписание" },
    { id: "routes", label: "Маршруты" },
  ];

  return (
    <header className="topbar">
      <div className="topbar-inner">
        <button
          className="brand"
          onClick={() => setTab("tickets")}
          aria-label="Железные дороги Снежной — на главную"
        >
          <span>Железные дороги Снежной</span>
        </button>
        <nav className="main-nav" aria-label="Основная навигация">
          {nav.map((item) => (
            <button
              key={item.id}
              className={`nav-link ${tab === item.id ? "active" : ""}`}
              onClick={() => setTab(item.id)}
            >
              {item.label}
            </button>
          ))}
        </nav>
        <div className="topbar-actions">
          {auth === "ready" && (
            <button
              className="cart-top-button"
              onClick={onCart}
              aria-label="Открыть корзину"
            >
              <span className="cart-icon">▤</span>
              <span>Корзина</span>
              {cartCount > 0 && <span className="cart-count">{cartCount}</span>}
            </button>
          )}
          {auth === "ready" ? (
            <div className="profile-menu">
              <button
                className={`profile-trigger ${tab === "profile" ? "active" : ""}`}
                onClick={() => setTab("profile")}
              >
                <span className="avatar"></span>
                <span>Личный кабинет</span>
                <span className="chevron">⌄</span>
              </button>
              <button className="logout-link" onClick={onLogout}>
                Выйти
              </button>
            </div>
          ) : auth === "loading" ? (
            <span className="auth-loading">Проверка входа…</span>
          ) : (
            <button className="login-link" onClick={onLogin}>
              Войти
            </button>
          )}
        </div>
      </div>
    </header>
  );
}

function Hero({
  title,
  subtitle,
  action,
}: {
  title: string;
  subtitle: string;
  action?: ReactNode;
}) {
  return (
    <section className="page-hero">
      <div className="hero-copy">
        <div className="eyebrow">ЛИЧНЫЙ КАБИНЕТ</div>
        <h1>{title}</h1>
        <p>{subtitle}</p>
      </div>
      {action && <div className="hero-action">{action}</div>}
    </section>
  );
}

function NoticeBar({
  notice,
  onClose,
}: {
  notice: Notice | null;
  onClose: () => void;
}) {
  if (!notice) return null;
  return (
    <div className={`notice notice--${notice.kind}`} role="status">
      {notice.text}
      <button onClick={onClose} aria-label="Закрыть">
        ×
      </button>
    </div>
  );
}

function EmptyState({
  title,
  text,
  action,
}: {
  title: string;
  text: string;
  action?: ReactNode;
}) {
  return (
    <div className="empty-state">
      <div className="empty-icon">◇</div>
      <h3>{title}</h3>
      <p>{text}</p>
      {action}
    </div>
  );
}

function TicketsPage({
  orders,
  loading,
  error,
  onBuy,
  onOpenOrder,
  onRefresh,
}: {
  orders: Order[];
  loading: boolean;
  error: string | null;
  onBuy: () => void;
  onOpenOrder: (order: Order) => void;
  onRefresh: () => void;
}) {
  return (
    <>
      <Hero
        title="Билеты"
        subtitle="Ваши поездки под покровительством Царицы"
        action={
          <button className="primary-button" onClick={onBuy}>
            Подобрать билет
          </button>
        }
      />
      <TicketsTable
        orders={orders}
        loading={loading}
        error={error}
        onRefresh={onRefresh}
        onOpenOrder={onOpenOrder}
      />
    </>
  );
}

function SchemaFields({
  errors,
  today,
  documentType,
  values,
  onChange,
}: {
  errors: Record<string, string>;
  today: string;
  documentType: DocumentType | undefined;
  values: Record<string, string>;
  onChange: (values: Record<string, string>) => void;
}) {
  const properties = documentType?.schema?.properties || {};
  const required = documentType?.schema?.required || [];
  if (!documentType)
    return (
      <div className="field-hint">Не удалось загрузить типы документов.</div>
    );
  const labelMap: Record<string, string> = {
    series: "Серия",
    number: "Номер",
    issuedAt: "Дата выдачи",
    issuedBy: "Кем выдан",
    departmentCode: "Код подразделения",
  };
  return (
    <div className="form-grid document-grid">
      {Object.entries(properties).map(([name, schema]) => (
        <label className="field" key={name}>
          <span>
            {labelMap[name] || schema.title || name}
            {required.includes(name) && <i> *</i>}
          </span>
          {schema.type === "string" && schema.format === "date" ? (
            <input
              type="date"
              max={today}
              name={`document.${name}`}
              aria-invalid={Boolean(errors[`document.${name}`])}
              aria-describedby={`error-document.${name}`}
              value={values[name] || ""}
              required={required.includes(name)}
              onChange={(event) =>
                onChange({ ...values, [name]: event.target.value })
              }
            />
          ) : schema.maxLength && schema.maxLength > 150 ? (
            <textarea
              rows={2}
              name={`document.${name}`}
              aria-invalid={Boolean(errors[`document.${name}`])}
              aria-describedby={`error-document.${name}`}
              value={values[name] || ""}
              required={required.includes(name)}
              minLength={schema.minLength}
              maxLength={schema.maxLength ?? 1000}
              placeholder={schema.description || "Введите значение"}
              onChange={(event) =>
                onChange({ ...values, [name]: event.target.value })
              }
            />
          ) : (
            <input
              name={`document.${name}`}
              aria-invalid={Boolean(errors[`document.${name}`])}
              aria-describedby={`error-document.${name}`}
              value={values[name] || ""}
              required={required.includes(name)}
              minLength={schema.minLength}
              maxLength={schema.maxLength ?? 1000}
              pattern={schema.pattern}
              placeholder={schema.description || "Введите значение"}
              onChange={(event) =>
                onChange({ ...values, [name]: event.target.value })
              }
            />
          )}
          {errors[`document.${name}`] && (
            <span className="field-error" id={`error-document.${name}`}>
              {errors[`document.${name}`]}
            </span>
          )}
        </label>
      ))}
    </div>
  );
}

function PassengerEditor({
  draft,
  documentTypes,
  benefits,
  saving,
  onChange,
  onClose,
  onSave,
  error,
}: {
  error: string | null;
  draft: PassengerDraft;
  documentTypes: DocumentType[];
  benefits: BenefitType[];
  saving: boolean;
  onChange: (draft: PassengerDraft) => void;
  onClose: () => void;
  onSave: (event: FormEvent<HTMLFormElement>) => void;
}) {
  const [submitted, setSubmitted] = useState(false);
  const selectedType = documentTypes.find(
    (item) => String(item.id) === draft.documentTypeId,
  );
  const errors = submitted
    ? passengerErrors(draft, selectedType, localToday())
    : {};
  const fieldError = (name: string) =>
    errors[name] ? (
      <span className="field-error" id={`error-${name}`}>
        {errors[name]}
      </span>
    ) : null;
  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !saving) onClose();
      }}
    >
      <form
        className="modal passenger-modal"
        role="dialog"
        aria-modal="true"
        aria-label={draft.id ? "Изменить пассажира" : "Новый пассажир"}
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setSubmitted(true);
          const failures = passengerErrors(draft, selectedType, localToday());
          if (Object.keys(failures).length) {
            const field = event.currentTarget.elements.namedItem(
              Object.keys(failures)[0],
            );
            if (field instanceof HTMLElement) field.focus();
            return;
          }
          onSave(event);
        }}
      >
        <fieldset className="form-fields" disabled={saving}>
          <div className="modal-header">
            <div>
              <span className="eyebrow">КАРТОТЕКА ФАТУИ</span>
              <h2>{draft.id ? "Изменить пассажира" : "Новый пассажир"}</h2>
            </div>
            <button type="button" className="close-button" onClick={onClose}>
              ×
            </button>
          </div>
          {Object.keys(errors).length > 0 && (
            <div className="inline-error" role="alert">
              Путевая служба Фатуи: проверьте выделенные поля.
            </div>
          )}
          {error && (
            <div className="inline-error" role="alert">
              {error}
            </div>
          )}
          <div className="form-section">
            <h3>Личные данные</h3>
            <div className="form-grid">
              <label className="field">
                <span>Фамилия *</span>
                <input
                  required
                  maxLength={100}
                  name="lastName"
                  aria-invalid={Boolean(errors.lastName)}
                  aria-describedby="error-lastName"
                  value={draft.lastName}
                  onChange={(event) =>
                    onChange({ ...draft, lastName: event.target.value })
                  }
                />
                {fieldError("lastName")}
              </label>
              <label className="field">
                <span>Имя *</span>
                <input
                  required
                  maxLength={100}
                  name="firstName"
                  aria-invalid={Boolean(errors.firstName)}
                  aria-describedby="error-firstName"
                  value={draft.firstName}
                  onChange={(event) =>
                    onChange({ ...draft, firstName: event.target.value })
                  }
                />
                {fieldError("firstName")}
              </label>
              <label className="field">
                <span>Отчество {draft.hasNoPatronymic ? "" : "*"}</span>
                <input
                  disabled={draft.hasNoPatronymic}
                  required={!draft.hasNoPatronymic}
                  maxLength={100}
                  name="patronymic"
                  aria-invalid={Boolean(errors.patronymic)}
                  aria-describedby="error-patronymic"
                  value={draft.patronymic}
                  onChange={(event) =>
                    onChange({ ...draft, patronymic: event.target.value })
                  }
                />
                {fieldError("patronymic")}
              </label>
              <label className="check-field">
                <input
                  type="checkbox"
                  checked={draft.hasNoPatronymic}
                  onChange={(event) =>
                    onChange({
                      ...draft,
                      hasNoPatronymic: event.target.checked,
                      patronymic: event.target.checked ? "" : draft.patronymic,
                    })
                  }
                />{" "}
                <span>Отчества нет</span>
              </label>
              <label className="field">
                <span>Дата рождения *</span>
                <input
                  type="date"
                  required
                  max={localToday()}
                  name="dateOfBirth"
                  aria-invalid={Boolean(errors.dateOfBirth)}
                  aria-describedby="error-dateOfBirth"
                  value={draft.dateOfBirth}
                  onChange={(event) =>
                    onChange({ ...draft, dateOfBirth: event.target.value })
                  }
                />
                {fieldError("dateOfBirth")}
              </label>
              <label className="field">
                <span>Льготная категория</span>
                <select
                  value={draft.benefitId}
                  onChange={(event) =>
                    onChange({ ...draft, benefitId: event.target.value })
                  }
                >
                  <option value="">Без льготы</option>
                  {benefits.map((benefit) => (
                    <option key={benefit.id} value={benefit.id}>
                      {benefit.name}
                    </option>
                  ))}
                </select>
              </label>
            </div>
          </div>
          <div className="form-section">
            <h3>Документ</h3>
            <label className="field">
              <span>Тип документа *</span>
              <select
                required
                name="documentTypeId"
                aria-invalid={Boolean(errors.documentTypeId)}
                aria-describedby="error-documentTypeId"
                value={draft.documentTypeId}
                onChange={(event) =>
                  onChange({
                    ...draft,
                    documentTypeId: event.target.value,
                    documentData: {},
                  })
                }
              >
                <option value="">Выберите документ</option>
                {documentTypes.map((type) => (
                  <option key={type.id} value={type.id}>
                    {type.name}
                  </option>
                ))}
              </select>
              {fieldError("documentTypeId")}
            </label>
            <SchemaFields
              errors={errors}
              today={localToday()}
              documentType={selectedType}
              values={draft.documentData}
              onChange={(documentData) => onChange({ ...draft, documentData })}
            />
          </div>
          <div className="modal-actions">
            <button
              type="button"
              className="secondary-button"
              onClick={onClose}
              disabled={saving}
            >
              Отмена
            </button>
            <button className="primary-button" disabled={saving}>
              {saving ? "Сохраняем…" : "Сохранить пассажира"}
            </button>
          </div>
        </fieldset>
      </form>
    </div>
  );
}

function ProfilePage({
  profile,
  passengers,
  benefits,
  onPhoneSave,
  onPassengerCreate,
  onPassengerEdit,
  onPassengerDelete,
  phoneSaving,
}: {
  profile: ClientProfile;
  passengers: Passenger[];
  benefits: BenefitType[];
  onPhoneSave: (phone: string) => Promise<void>;
  onPassengerCreate: () => void;
  onPassengerEdit: (passenger: Passenger) => void;
  onPassengerDelete: (passenger: Passenger) => void;
  phoneSaving: boolean;
}) {
  const [phone, setPhone] = useState(profile.phone || "");
  const [phoneMessage, setPhoneMessage] = useState("");
  return (
    <>
      <Hero title="Профиль" subtitle="Личная картотека путевой службы Фатуи" />
      <div className="profile-layout">
        <section className="panel profile-card">
          <div className="panel-heading">
            <div>
              <span className="eyebrow">УЧЁТНАЯ ЗАПИСЬ</span>
              <h2>Контактные данные</h2>
            </div>
            <span className="avatar avatar--large"></span>
          </div>
          <div className="profile-id">
            <span>Номер профиля</span>
            <strong>#{profile.id}</strong>
          </div>
          <form
            className="phone-form"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              const error = phoneError(phone.trim());
              setPhoneMessage(error);
              if (!error)
                void onPhoneSave(phone.trim()).catch((error) =>
                  setPhoneMessage(errorText(error)),
                );
            }}
          >
            <label className="field">
              <span>Номер телефона</span>
              <input
                type="tel"
                disabled={phoneSaving}
                aria-invalid={Boolean(phoneMessage)}
                aria-describedby="phone-error"
                value={phone}
                maxLength={32}
                placeholder="+7 900 000-00-00"
                pattern="^\+?[0-9][0-9 ()-]{5,30}[0-9]$"
                onChange={(event) => {
                  setPhone(event.target.value);
                  setPhoneMessage("");
                }}
              />
            </label>
            {phoneMessage && (
              <p id="phone-error" className="field-error" role="alert">
                {phoneMessage}
              </p>
            )}
            <button className="primary-button" disabled={phoneSaving}>
              {phoneSaving ? "Сохраняем…" : "Сохранить телефон"}
            </button>
          </form>
        </section>
        <section className="panel passengers-panel">
          <div className="panel-heading">
            <div>
              <span className="eyebrow">ДЛЯ ПОКУПКИ БИЛЕТОВ</span>
              <h2>Пассажиры</h2>
            </div>
            <button className="primary-button" onClick={onPassengerCreate}>
              ＋ Добавить
            </button>
          </div>
          {passengers.length === 0 ? (
            <EmptyState
              title="Пассажиры не добавлены"
              text="Добавьте пассажира и его документ — это понадобится при добавлении билета в корзину."
              action={
                <button
                  className="secondary-button"
                  onClick={onPassengerCreate}
                >
                  Добавить пассажира
                </button>
              }
            />
          ) : (
            <div className="passenger-list">
              {passengers.map((passenger) => (
                <article className="passenger-row" key={passenger.id}>
                  <div className="passenger-avatar">{`${passenger.firstName[0] || ""}${passenger.lastName[0] || ""}`}</div>
                  <div className="passenger-main">
                    <strong>
                      {passenger.lastName} {passenger.firstName}{" "}
                      {passenger.patronymic || ""}
                    </strong>
                    <span>Дата рождения: {passenger.dateOfBirth}</span>
                    <span>
                      {benefits.find((item) => item.id === passenger.benefitId)
                        ?.name || "Без льготы"}
                    </span>
                  </div>
                  <div className="passenger-actions">
                    <button
                      className="text-action"
                      onClick={() => onPassengerEdit(passenger)}
                    >
                      Изменить
                    </button>
                    <button
                      className="text-action danger"
                      onClick={() => onPassengerDelete(passenger)}
                    >
                      Удалить
                    </button>
                  </div>
                </article>
              ))}
            </div>
          )}
        </section>
      </div>
    </>
  );
}

function PurchaseDialog({
  passengers,
  benefits,
  onClose,
  onAdded,
  initialTickets,
  initialTrip,
  onCreatePassenger,
}: {
  initialTickets?: Ticket[];
  initialTrip?: Trip | null;
  onCreatePassenger: () => void;
  passengers: Passenger[];
  benefits: BenefitType[];
  onClose: () => void;
  onAdded: () => Promise<void>;
}) {
  const [tickets, setTickets] = useState<Ticket[]>(initialTickets || []);
  const [journey, setJourney] = useState<Trip | null>(initialTrip || null);
  const selectionVersion = useRef(0);
  const [availability, setAvailability] = useState<
    Record<string, AvailabilityResult>
  >({});
  const [passengerId, setPassengerId] = useState(
    passengers[0] ? String(passengers[0].id) : "",
  );
  const [prices, setPrices] = useState<Record<string, TicketPrice>>({});
  const [loading, setLoading] = useState(Boolean(initialTickets?.length));
  const [pricing, setPricing] = useState(false);
  const [priceError, setPriceError] = useState<string | null>(null);
  const [priceRetry, setPriceRetry] = useState(0);
  const priceVersion = useRef(0);
  const [adding, setAdding] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const currentPassenger = passengers.find(
    (item) => String(item.id) === passengerId,
  );
  const benefitType = benefits.find(
    (item) => item.id === currentPassenger?.benefitId,
  )?.code;

  async function selectTickets(found: Ticket[]) {
    const version = ++selectionVersion.current;
    setLoading(true);
    setError(null);
    setNotice(null);
    setTickets([]);
    setAvailability({});
    setPrices({});
    setPriceError(null);
    setPricing(false);
    try {
      const checks = [];
      for (let i = 0; i < found.length; i += 100)
        checks.push(
          ...(
            await api.availability(
              found.slice(i, i + 100).map((t) => t.ticketId),
            )
          ).results,
        );
      if (version !== selectionVersion.current) return;
      setAvailability(
        Object.fromEntries(checks.map((item) => [item.ticketId, item])),
      );
      setTickets(found);
    } catch (err) {
      if (version === selectionVersion.current) setError(errorText(err));
    } finally {
      if (version === selectionVersion.current) setLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    const version = ++selectionVersion.current;
    if (initialTickets?.length) {
      const load = async () => {
        const checks: AvailabilityResult[] = [];
        for (let i = 0; i < initialTickets.length; i += 100)
          checks.push(
            ...(
              await api.availability(
                initialTickets.slice(i, i + 100).map((t) => t.ticketId),
              )
            ).results,
          );
        if (active && version === selectionVersion.current)
          setAvailability(
            Object.fromEntries(checks.map((item) => [item.ticketId, item])),
          );
      };
      void load()
        .catch((error) => {
          if (active && version === selectionVersion.current) {
            setError(errorText(error));
            setTickets([]);
          }
        })
        .finally(() => {
          if (active && version === selectionVersion.current) setLoading(false);
        });
    }
    return () => {
      active = false;
    };
  }, [initialTickets]);

  useEffect(() => {
    let active = true;
    const version = ++priceVersion.current;
    const availableTickets = tickets.filter(
      (ticket) => availability[ticket.ticketId]?.available,
    );

    setPrices({});
    setPriceError(null);

    if (!passengerId || availableTickets.length === 0) {
      setPricing(false);
      return () => {
        active = false;
      };
    }

    const loadPrices = async () => {
      setPricing(true);
      try {
        const calculated: TicketPrice[] = [];
        for (let index = 0; index < availableTickets.length; index += 100) {
          const chunk = availableTickets.slice(index, index + 100);
          const result = await api.rate(
            chunk.map((ticket) => ({
              ticketId: ticket.ticketId,
              benefitType,
            })),
          );
          if (!result.items || result.items.length !== chunk.length)
            throw new Error(
              "Не удалось рассчитать стоимость всех доступных мест.",
            );
          calculated.push(...result.items);
        }

        if (active && version === priceVersion.current)
          setPrices(
            Object.fromEntries(
              calculated.map((price) => [price.ticketId, price]),
            ),
          );
      } catch (err) {
        if (active && version === priceVersion.current)
          setPriceError(errorText(err));
      } finally {
        if (active && version === priceVersion.current) setPricing(false);
      }
    };

    void loadPrices();
    return () => {
      active = false;
    };
  }, [tickets, availability, passengerId, benefitType, priceRetry]);

  async function add(ticket: Ticket) {
    if (!passengerId) {
      setError("Выберите пассажира.");
      return;
    }
    if (!prices[ticket.ticketId]) {
      setError(
        "Стоимость билета ещё не рассчитана. Дождитесь завершения расчёта.",
      );
      return;
    }
    setAdding(true);
    setError(null);
    try {
      await api.addCartItem(ticket.ticketId, Number(passengerId));
      await onAdded();
      setNotice(
        `Место ${ticket.carriageSeatId} добавлено в корзину. Путевая служба Снежной ждёт вашего подтверждения.`,
      );
    } catch (err) {
      setError(errorText(err));
    } finally {
      setAdding(false);
    }
  }

  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !adding) onClose();
      }}
    >
      <div
        className="modal purchase-modal"
        role="dialog"
        aria-modal="true"
        aria-label="Выбор билета"
      >
        <div className="modal-header">
          <div>
            <span className="eyebrow">ПУТЕВАЯ СЛУЖБА ФАТУИ</span>
            <h2>Подобрать билет</h2>
          </div>
          <button className="close-button" onClick={onClose}>
            ×
          </button>
        </div>
        <p className="modal-intro">
          Выберите направление, дату и удобное место. Стоимость рассчитывается с
          учётом льгот выбранного пассажира.
        </p>
        {passengers.length === 0 ? (
          <EmptyState
            title="Сначала добавьте пассажира"
            text="Для добавления билета в корзину нужен пассажир с документом."
            action={
              <button className="primary-button" onClick={onCreatePassenger}>
                Добавить пассажира
              </button>
            }
          />
        ) : (
          <>
            {journey ? (
              <div className="chosen-trip">
                <div>
                  <strong>Рейс № {journey.id}</strong>
                  <span>
                    {dateTime(journey.departure)} — {dateTime(journey.arrival)}
                  </span>
                </div>
                <button
                  className="text-action"
                  disabled={adding || loading}
                  onClick={() => {
                    setJourney(null);
                    void selectTickets([]);
                  }}
                >
                  Изменить поиск
                </button>
              </div>
            ) : (
              <JourneySearch
                onSelect={(found, trip) => {
                  setJourney(trip || null);
                  void selectTickets(found);
                }}
              />
            )}
            {loading && (
              <div className="loading-state">Проверяем свободные места…</div>
            )}
            <label className="field passenger-select">
              <span>Пассажир для покупки</span>
              <select
                disabled={adding || loading}
                value={passengerId}
                onChange={(event) => setPassengerId(event.target.value)}
              >
                <option value="">Выберите пассажира</option>
                {passengers.map((item) => (
                  <option value={item.id} key={item.id}>
                    {item.lastName} {item.firstName} {item.patronymic || ""}
                  </option>
                ))}
              </select>
            </label>
            {notice && <div className="inline-message">{notice}</div>}
            {error && <div className="inline-error">{error}</div>}
            {pricing && (
              <div className="loading-state">
                Рассчитываем стоимость доступных мест…
              </div>
            )}
            {priceError && (
              <div className="inline-error" role="alert">
                {priceError}{" "}
                <button
                  className="text-action"
                  disabled={pricing || loading}
                  onClick={() => setPriceRetry((value) => value + 1)}
                >
                  Повторить расчёт
                </button>
              </div>
            )}
            {tickets.length > 0 && (
              <div className="available-ticket-list">
                {tickets.map((ticket) => {
                  const availabilityItem = availability[ticket.ticketId];
                  const price = prices[ticket.ticketId];
                  const unavailable =
                    availabilityItem && !availabilityItem.available;
                  return (
                    <article
                      className={`available-ticket ${unavailable ? "unavailable" : ""}`}
                      key={ticket.ticketId}
                    >
                      <div className="seat-icon">{ticket.carriageSeatId}</div>
                      <div className="available-ticket-main">
                        <strong>
                          Рейс № {ticket.tripId} · вагон {ticket.carriageId}
                        </strong>
                        <span>
                          Место {ticket.carriageSeatId} ·{" "}
                          {ticket.ticketType.name}
                        </span>
                        <span className="table-subtext">
                          {shortId(ticket.ticketId)}
                        </span>
                      </div>
                      <div className="available-ticket-side">
                        {price ? (
                          <strong className="price-cell">
                            {money(price.finalPrice, price.currency)}
                          </strong>
                        ) : (
                          <span className="availability-note">
                            {availabilityItem
                              ? availabilityItem.available
                                ? pricing
                                  ? "Рассчитываем цену…"
                                  : priceError
                                    ? "Цена не рассчитана"
                                    : "Доступен"
                                : "Недоступен"
                              : "Проверка не выполнена"}
                          </span>
                        )}
                        {unavailable ? (
                          <span className={statusClass("BOOKED")}>
                            Недоступен
                          </span>
                        ) : (
                          <button
                            className="secondary-button small"
                            disabled={
                              !passengerId ||
                              adding ||
                              loading ||
                              pricing ||
                              !price
                            }
                            onClick={() => void add(ticket)}
                          >
                            В корзину
                          </button>
                        )}
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </>
        )}
        <div className="modal-actions">
          <button
            className="secondary-button"
            onClick={onClose}
            disabled={adding}
          >
            Закрыть
          </button>
        </div>
      </div>
    </div>
  );
}

function CartDialog({
  cart,
  passengers,
  benefits,
  onClose,
  onRemoved,
  onCheckout,
}: {
  cart: CartItem[];
  passengers: Passenger[];
  benefits: BenefitType[];
  onClose: () => void;
  onRemoved: () => Promise<void>;
  onCheckout: () => Promise<void>;
}) {
  const [details, setDetails] = useState<
    Record<string, { ticket?: Ticket; price?: TicketPrice; error?: string }>
  >({});
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [checkoutBusy, setCheckoutBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    async function load() {
      setLoading(true);
      setError(null);
      const results = await Promise.all(
        cart.map(async (item) => {
          try {
            const ticket = await api.ticket(item.ticketId);
            const passenger = passengers.find(
              (candidate) => candidate.id === item.passengerId,
            );
            const benefitType = benefits.find(
              (candidate) => candidate.id === passenger?.benefitId,
            )?.code;
            const priceResult = await api.rate([
              { ticketId: item.ticketId, benefitType },
            ]);
            return [
              item.cartItemId,
              { ticket, price: priceResult.items[0] },
            ] as const;
          } catch (err) {
            return [item.cartItemId, { error: errorText(err) }] as const;
          }
        }),
      );
      if (active) setDetails(Object.fromEntries(results));
      if (active) setLoading(false);
    }
    void load();
    return () => {
      active = false;
    };
  }, [cart, passengers, benefits]);

  async function remove(item: CartItem) {
    setBusyId(item.cartItemId);
    setError(null);
    try {
      await api.removeCartItem(item.cartItemId);
      await onRemoved();
    } catch (err) {
      setError(errorText(err));
    } finally {
      setBusyId(null);
    }
  }

  async function checkout() {
    if (!cart.length) return;
    setCheckoutBusy(true);
    setError(null);
    try {
      await onCheckout();
    } catch (err) {
      setError(errorText(err));
    } finally {
      setCheckoutBusy(false);
    }
  }

  const total = cart.reduce(
    (sum, item) => sum + (details[item.cartItemId]?.price?.finalPrice || 0),
    0,
  );
  const currency =
    cart
      .map((item) => details[item.cartItemId]?.price?.currency)
      .find(Boolean) || "RUB";

  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !checkoutBusy) onClose();
      }}
    >
      <div
        className="modal cart-modal"
        role="dialog"
        aria-modal="true"
        aria-label="Корзина"
      >
        <div className="modal-header">
          <div>
            <span className="eyebrow">ПЕРЕД ОФОРМЛЕНИЕМ</span>
            <h2>
              Корзина <span className="muted-count">{cart.length}</span>
            </h2>
          </div>
          <button className="close-button" onClick={onClose}>
            ×
          </button>
        </div>
        {error && <div className="inline-error">{error}</div>}
        {cart.length === 0 ? (
          <EmptyState
            title="Корзина пуста"
            text="Найдите билет по номеру рейса и вагона, чтобы добавить его сюда."
          />
        ) : loading ? (
          <div className="loading-state">
            <span className="spinner" /> Рассчитываем стоимость…
          </div>
        ) : (
          <>
            <div className="cart-lines">
              {cart.map((item) => {
                const info = details[item.cartItemId];
                const passenger = passengers.find(
                  (candidate) => candidate.id === item.passengerId,
                );
                return (
                  <article className="cart-line" key={item.cartItemId}>
                    <div className="seat-icon">
                      {info?.ticket?.carriageSeatId ?? "—"}
                    </div>
                    <div className="cart-line-copy">
                      <strong>
                        {info?.ticket
                          ? `Рейс № ${info.ticket.tripId} · вагон ${info.ticket.carriageId}`
                          : shortId(item.ticketId)}
                      </strong>
                      <span>
                        {info?.ticket
                          ? `Место ${info.ticket.carriageSeatId} · ${info.ticket.ticketType.name}`
                          : info?.error || "Данные билета недоступны"}
                      </span>
                      <span>
                        Пассажир:{" "}
                        {passenger
                          ? `${passenger.lastName} ${passenger.firstName}`
                          : "не найден"}
                      </span>
                    </div>
                    <div className="cart-line-side">
                      <strong>
                        {info?.price
                          ? money(info.price.finalPrice, info.price.currency)
                          : "—"}
                      </strong>
                      <button
                        className="text-action danger"
                        onClick={() => void remove(item)}
                        disabled={busyId === item.cartItemId}
                      >
                        {busyId === item.cartItemId ? "Удаляем…" : "Убрать"}
                      </button>
                    </div>
                  </article>
                );
              })}
            </div>
            <div className="cart-total">
              <span>Итого</span>
              <strong>{money(total, currency)}</strong>
            </div>
          </>
        )}
        <div className="modal-actions">
          <button
            className="secondary-button"
            onClick={onClose}
            disabled={checkoutBusy}
          >
            Продолжить выбор
          </button>
          <button
            className="primary-button"
            onClick={() => void checkout()}
            disabled={
              !cart.length ||
              loading ||
              checkoutBusy ||
              cart.some((item) => !details[item.cartItemId]?.price)
            }
          >
            {checkoutBusy ? "Оформляем…" : "Оформить заказ"}
          </button>
        </div>
      </div>
    </div>
  );
}

function OrderDialog({
  order,
  payment,
  paymentLoading,
  onClose,
  onRefresh,
  onPay,
  paymentBusy,
}: {
  order: Order;
  payment: PaymentSession | null;
  paymentLoading: boolean;
  onClose: () => void;
  onRefresh: () => Promise<void>;
  onPay: (outcome: "SUCCESS" | "FAILURE") => Promise<void>;
  paymentBusy: boolean;
}) {
  const active = ["CREATED", "IN_PROGRESS", "CANCELLING"].includes(
    order.status,
  );
  return (
    <div
      className="modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !paymentBusy) onClose();
      }}
    >
      <div
        className="modal order-modal"
        role="dialog"
        aria-modal="true"
        aria-label="Состояние заказа"
      >
        <div className="modal-header">
          <div>
            <span className="eyebrow">ЗАКАЗ {shortId(order.orderId)}</span>
            <h2>Состояние заказа</h2>
          </div>
          <button className="close-button" onClick={onClose}>
            ×
          </button>
        </div>
        <div className="order-status-block">
          <span className={statusClass(order.status)}>
            {orderStatus(order.status)}
          </span>
          <span className="order-total">
            {money(order.totalAmount, order.currencyCode)}
          </span>
        </div>
        <div className="order-meta">
          <div>
            <span>Создан</span>
            <strong>{dateTime(order.createdAt)}</strong>
          </div>
          <div>
            <span>Формирование билетов</span>
            <strong>{fulfillmentStatus(order.fulfillmentStatus)}</strong>
          </div>
        </div>
        {order.failureDescription && (
          <div className="inline-error">
            Не удалось оформить заказ. Проверьте корзину.
          </div>
        )}
        <div className="order-items">
          <h3>Билеты в заказе</h3>
          {order.items.map((item: OrderItem) => (
            <div className="order-item-row" key={item.ticketId}>
              <div>
                <strong>
                  {item.tripId ? `Рейс № ${item.tripId}` : "Рейс"} ·{" "}
                  {item.ticketTypeName || item.ticketTypeCode || "Билет"}
                </strong>
                <span>
                  Вагон {item.carriageId ?? "—"} · место{" "}
                  {item.carriageSeatId ?? "—"}
                </span>
                <span className="table-subtext">{item.ticketId}</span>
              </div>
              <strong>{money(item.price, item.currencyCode)}</strong>
            </div>
          ))}
        </div>
        {(order.paymentSessionId || payment) && (
          <section className="payment-panel">
            <div className="panel-heading">
              <div>
                <span className="eyebrow">ПЛАТЁЖ</span>
                <h3>Оплата</h3>
              </div>
              {payment && (
                <span className={statusClass(payment.status)}>
                  {(
                    {
                      OPEN: "Ожидает оплаты",
                      PAID: "Оплачен",
                      CANCELLED: "Отменён",
                      EXPIRED: "Срок оплаты истёк",
                      REFUNDED: "Возврат выполнен",
                    } as Record<string, string>
                  )[payment.status] || "Обрабатывается"}
                </span>
              )}
            </div>
            {paymentLoading ? (
              <div className="loading-state compact">
                <span className="spinner" /> Загружаем оплату…
              </div>
            ) : payment ? (
              <>
                <div className="payment-details">
                  <span>Сумма</span>
                  <strong>{money(payment.amount, payment.currencyCode)}</strong>
                  <span>Действует до</span>
                  <strong>{dateTime(payment.expiresAt)}</strong>
                </div>
                {payment.status === "OPEN" && (
                  <div className="simulator-actions">
                    <div className="field-hint">
                      Тестовая оплата. Деньги не списываются.
                    </div>
                    <div className="button-row">
                      <button
                        className="secondary-button"
                        onClick={() => void onPay("FAILURE")}
                        disabled={paymentBusy}
                      >
                        {paymentBusy ? "Отправляем…" : "Отклонить оплату"}
                      </button>
                      <button
                        className="primary-button"
                        onClick={() => void onPay("SUCCESS")}
                        disabled={paymentBusy}
                      >
                        {paymentBusy ? "Отправляем…" : "Оплатить (тест)"}
                      </button>
                    </div>
                  </div>
                )}
                {payment.status === "PAID" && (
                  <div className="inline-message">
                    {order.status === "BOOKING_SUCCESS"
                      ? "Оплата и бронирование подтверждены. Счастливого пути под покровительством Царицы."
                      : "Платёж принят. Подтверждаем бронирование…"}
                  </div>
                )}
                {payment.status !== "OPEN" && payment.status !== "PAID" && (
                  <div className="inline-message">
                    Оплата в состоянии{" "}
                    {(
                      {
                        OPEN: "Ожидает оплаты",
                        PAID: "Оплачен",
                        CANCELLED: "Отменён",
                        EXPIRED: "Срок оплаты истёк",
                        REFUNDED: "Возврат выполнен",
                      } as Record<string, string>
                    )[payment.status] || "Обрабатывается"}
                    .
                  </div>
                )}
              </>
            ) : (
              <div className="field-hint">Не удалось загрузить оплату.</div>
            )}
          </section>
        )}
        {!payment && order.status === "IN_PROGRESS" && (
          <div className="inline-message">Бронируем места. Подождите…</div>
        )}
        {active && (
          <div className="workflow-note">
            <span className="spinner spinner--small" /> Оформляем заказ…
          </div>
        )}
        <div className="modal-actions">
          <button className="secondary-button" onClick={() => void onRefresh()}>
            Обновить статус
          </button>
          <button className="primary-button" onClick={onClose}>
            Готово
          </button>
        </div>
      </div>
    </div>
  );
}

export default function App() {
  const [auth, setAuth] = useState<AuthState>("loading");
  const checkoutAttempt = useRef<{ fingerprint: string; key: string } | null>(
    null,
  );
  const paymentAttempt = useRef<{
    sessionId: string;
    outcome: string;
    key: string;
  } | null>(null);
  const [profile, setProfile] = useState<ClientProfile | null>(null);
  const [tab, setTab] = useState<Tab>("tickets");
  const [orders, setOrders] = useState<Order[]>([]);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [ordersError, setOrdersError] = useState<string | null>(null);
  const [passengers, setPassengers] = useState<Passenger[]>([]);
  const [documentTypes, setDocumentTypes] = useState<DocumentType[]>([]);
  const [benefits, setBenefits] = useState<BenefitType[]>([]);
  const [cart, setCart] = useState<CartItem[]>([]);
  const [notice, setNotice] = useState<Notice | null>(null);
  const [authError, setAuthError] = useState<string | null>(null);
  const [purchaseOpen, setPurchaseOpen] = useState(false);
  const [initialTickets, setInitialTickets] = useState<Ticket[]>([]);
  const [initialTrip, setInitialTrip] = useState<Trip | null>(null);
  const [cartOpen, setCartOpen] = useState(false);
  const [passengerDraft, setPassengerDraft] = useState<PassengerDraft | null>(
    null,
  );
  const [passengerSaving, setPassengerSaving] = useState(false);
  const [passengerError, setPassengerError] = useState<string | null>(null);
  const [phoneSaving, setPhoneSaving] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState<Order | null>(null);
  const [payment, setPayment] = useState<PaymentSession | null>(null);
  const [paymentLoading, setPaymentLoading] = useState(false);
  const [paymentBusy, setPaymentBusy] = useState(false);

  const loadDictionaries = useCallback(async () => {
    try {
      const [types, benefitList] = await Promise.all([
        api.documentTypes(),
        api.benefitTypes(),
      ]);
      setDocumentTypes(types);
      setBenefits(benefitList);
    } catch (error) {
      setNotice({
        kind: "error",
        text: `Не удалось загрузить данные: ${errorText(error)}`,
      });
    }
  }, []);

  const orderRequest = useRef(0);
  const refreshOrders = useCallback(async () => {
    const request = ++orderRequest.current;
    setOrdersLoading(true);
    setOrdersError(null);
    try {
      const all = await loadOrders(api.orders);
      if (request === orderRequest.current) setOrders(all);
    } catch (error) {
      if (request === orderRequest.current) setOrdersError(errorText(error));
    } finally {
      if (request === orderRequest.current) setOrdersLoading(false);
    }
  }, []);

  const refreshPassengers = useCallback(async () => {
    setPassengers(await api.passengers());
  }, []);

  const refreshCart = useCallback(async () => {
    setCart(await api.cart());
  }, []);

  const enterApplication = useCallback(async () => {
    try {
      let current: ClientProfile;
      try {
        current = await api.profile();
      } catch (error) {
        if (error instanceof ApiError && error.status === 404)
          current = await api.createProfile();
        else throw error;
      }
      setProfile(current);
      setAuth("ready");
      setAuthError(null);
      await Promise.all([
        refreshOrders(),
        refreshPassengers().catch((error) =>
          setNotice({
            kind: "error",
            text: `Не удалось загрузить пассажиров: ${errorText(error)}`,
          }),
        ),
        refreshCart().catch((error) =>
          setNotice({
            kind: "error",
            text: `Не удалось загрузить корзину: ${errorText(error)}`,
          }),
        ),
      ]);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        setAuth("guest");
        setAuthError(null);
      } else if (error instanceof ApiError && error.status === 403) {
        setAuth("error");
        setAuthError("У вас нет доступа к этому профилю.");
      } else {
        setAuth("error");
        setAuthError(`Не удалось загрузить профиль: ${errorText(error)}`);
      }
    }
  }, [refreshCart, refreshOrders, refreshPassengers]);

  useEffect(() => {
    const handleUnauthorized = () => {
      setAuth("guest");
      setProfile(null);
      setOrders([]);
      setPassengers([]);
      setCart([]);
      setSelectedOrder(null);
      setPayment(null);
      setPurchaseOpen(false);
      setCartOpen(false);
      setPassengerDraft(null);
      setInitialTickets([]);
      if (auth === "ready")
        setNotice({
          kind: "info",
          text: "Сессия завершилась. Войдите в аккаунт, чтобы продолжить.",
        });
    };
    window.addEventListener("railbooking:unauthorized", handleUnauthorized);
    return () =>
      window.removeEventListener(
        "railbooking:unauthorized",
        handleUnauthorized,
      );
  }, [auth]);

  useEffect(() => {
    const handlePageShow = (event: PageTransitionEvent) => {
      if (event.persisted) window.location.reload();
    };
    window.addEventListener("pageshow", handlePageShow);
    return () => window.removeEventListener("pageshow", handlePageShow);
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      void Promise.all([loadDictionaries(), enterApplication()]);
    }, 0);
    return () => window.clearTimeout(timer);
  }, [enterApplication, loadDictionaries]);

  useEffect(() => {
    if (auth !== "ready") return;
    const hasActiveOrders = orders.some((order) =>
      ["CREATED", "IN_PROGRESS", "CANCELLING"].includes(order.status),
    );
    if (!hasActiveOrders) return;
    const timer = window.setInterval(() => {
      void Promise.all([refreshOrders(), refreshCart()]).catch((error) =>
        setNotice({ kind: "error", text: errorText(error) }),
      );
    }, 6000);
    return () => window.clearInterval(timer);
  }, [auth, orders, refreshOrders, refreshCart]);

  const selectedOrderId = selectedOrder?.orderId;
  useEffect(() => {
    if (!selectedOrderId) return;
    let active = true;
    const loadDetail = async () => {
      try {
        const latest = await api.order(selectedOrderId);
        if (!active) return;
        setSelectedOrder(latest);
        setPaymentLoading(true);
        try {
          const currentPayment = latest.paymentSessionId
            ? await api.payment(latest.paymentSessionId)
            : await api.paymentByOrder(latest.orderId);
          if (active) setPayment(currentPayment);
        } catch (error) {
          if (!(error instanceof ApiError && error.status === 404)) throw error;
        } finally {
          if (active) setPaymentLoading(false);
        }
        const currentCart = await api.cart();
        if (active) setCart(currentCart);
        if (["BOOKING_SUCCESS", "SUCCESS", "FAILED"].includes(latest.status))
          void refreshOrders();
      } catch (error) {
        if (active) setNotice({ kind: "error", text: errorText(error) });
      }
    };
    void loadDetail();
    const timer = window.setInterval(() => {
      void loadDetail();
    }, 5000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [selectedOrderId, refreshOrders]);

  function beginLogin() {
    window.location.assign("/auth/login");
  }
  function logout() {
    orderRequest.current++;
    checkoutAttempt.current = null;
    paymentAttempt.current = null;
    setAuth("guest");
    setProfile(null);
    setOrders([]);
    setOrdersError(null);
    setPassengers([]);
    setCart([]);
    setSelectedOrder(null);
    setPayment(null);
    setPurchaseOpen(false);
    setCartOpen(false);
    setPassengerDraft(null);
    setInitialTickets([]);
    setTab("tickets");
    window.location.replace("/auth/logout");
  }

  async function savePhone(phone: string) {
    setPhoneSaving(true);
    try {
      const updated = await api.updatePhone(phone.trim() || null);
      setProfile(updated);
      setNotice({ kind: "success", text: "Номер телефона сохранён." });
    } catch (error) {
      setNotice({ kind: "error", text: errorText(error) });
    } finally {
      setPhoneSaving(false);
    }
  }

  function createPassenger() {
    setPassengerError(null);
    setPassengerDraft({
      ...emptyPassenger,
      documentTypeId: documentTypes[0] ? String(documentTypes[0].id) : "",
    });
  }

  async function editPassenger(passenger: Passenger) {
    setPassengerError(null);
    setPassengerDraft(null);
    try {
      const document = await api.passengerDocument(passenger.id);
      setPassengerDraft({
        id: passenger.id,
        firstName: passenger.firstName,
        lastName: passenger.lastName,
        hasNoPatronymic: passenger.hasNoPatronymic,
        patronymic: passenger.patronymic || "",
        dateOfBirth: passenger.dateOfBirth,
        benefitId: passenger.benefitId ? String(passenger.benefitId) : "",
        documentTypeId: String(document.documentTypeId),
        documentData: Object.fromEntries(
          Object.entries(document.documentData || {}).map(([key, value]) => [
            key,
            String(value),
          ]),
        ),
      });
    } catch (error) {
      setNotice({
        kind: "error",
        text: `Не удалось открыть документ пассажира: ${errorText(error)}`,
      });
    }
  }

  async function savePassenger(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!passengerDraft) return;
    if (!passengerDraft.documentTypeId) {
      setNotice({ kind: "error", text: "Выберите тип документа." });
      return;
    }
    setPassengerSaving(true);
    setPassengerError(null);
    try {
      const draft = passengerDraft;
      const document = {
        documentTypeId: Number(draft.documentTypeId),
        documentData: Object.fromEntries(
          Object.entries(draft.documentData).filter(
            ([, value]) => value.trim() !== "",
          ),
        ),
      };
      if (draft.id) {
        const updateBody: Record<string, unknown> = {
          firstName: draft.firstName,
          lastName: draft.lastName,
          hasNoPatronymic: draft.hasNoPatronymic,
          patronymic: draft.hasNoPatronymic ? null : draft.patronymic,
          dateOfBirth: draft.dateOfBirth,
        };
        if (draft.benefitId) updateBody.benefitId = Number(draft.benefitId);
        else updateBody.clearBenefit = true;
        await api.updatePassenger(draft.id, updateBody);
        await api.replacePassengerDocument(draft.id, document);
      } else {
        await api.createPassenger({
          firstName: draft.firstName,
          lastName: draft.lastName,
          hasNoPatronymic: draft.hasNoPatronymic,
          patronymic: draft.hasNoPatronymic ? null : draft.patronymic,
          dateOfBirth: draft.dateOfBirth,
          benefitId: draft.benefitId ? Number(draft.benefitId) : null,
          document,
        });
      }
      setPassengerDraft(null);
      await refreshPassengers();
      setNotice({
        kind: "success",
        text: draft.id
          ? "Картотека Фатуи обновлена. Данные пассажира сохранены."
          : "Пассажир внесён в путевую картотеку Фатуи.",
      });
    } catch (error) {
      setPassengerError(errorText(error));
    } finally {
      setPassengerSaving(false);
    }
  }

  async function deletePassenger(passenger: Passenger) {
    if (
      !window.confirm(
        `Удалить пассажира ${passenger.lastName} ${passenger.firstName}?`,
      )
    )
      return;
    try {
      await api.deletePassenger(passenger.id);
      await refreshPassengers();
      await refreshCart();
      setNotice({ kind: "success", text: "Пассажир удалён." });
    } catch (error) {
      setNotice({ kind: "error", text: errorText(error) });
    }
  }

  async function checkout() {
    const ids = cart.map((item) => item.cartItemId);
    const fingerprint = [...ids].sort().join(",");
    if (checkoutAttempt.current?.fingerprint !== fingerprint)
      checkoutAttempt.current = { fingerprint, key: uid() };
    const created = await api.createOrder(ids, checkoutAttempt.current.key);
    checkoutAttempt.current = null;
    setCartOpen(false);
    setPayment(null);
    setSelectedOrder(created);
    await Promise.all([refreshCart(), refreshOrders()]);
  }

  async function pay(outcome: "SUCCESS" | "FAILURE") {
    if (!payment?.paymentSessionId) return;
    setPaymentBusy(true);
    try {
      const sessionId = payment.paymentSessionId;
      if (
        paymentAttempt.current?.sessionId !== sessionId ||
        paymentAttempt.current.outcome !== outcome
      )
        paymentAttempt.current = { sessionId, outcome, key: uid() };
      const updated = await api.paymentAttempt(
        sessionId,
        outcome,
        paymentAttempt.current.key,
      );
      paymentAttempt.current = null;
      setPayment(updated);
      setNotice({
        kind: outcome === "SUCCESS" ? "success" : "info",
        text:
          outcome === "SUCCESS"
            ? "Оплата принята. Счастливого пути под покровительством Царицы."
            : "Оплата отклонена. Можно попробовать снова.",
      });
      await refreshOrders();
    } catch (error) {
      setNotice({ kind: "error", text: errorText(error) });
    } finally {
      setPaymentBusy(false);
    }
  }

  async function refreshOrderDetail() {
    if (!selectedOrder) return;
    try {
      const latest = await api.order(selectedOrder.orderId);
      setSelectedOrder(latest);
      try {
        setPayment(
          latest.paymentSessionId
            ? await api.payment(latest.paymentSessionId)
            : await api.paymentByOrder(latest.orderId),
        );
      } catch (error) {
        if (!(error instanceof ApiError && error.status === 404)) throw error;
      }
      await refreshOrders();
    } catch (error) {
      setNotice({ kind: "error", text: errorText(error) });
    }
  }

  const pageTitle =
    tab === "tickets"
      ? "Билеты"
      : tab === "profile"
        ? "Профиль"
        : tab === "schedule"
          ? "Расписание"
          : "Маршруты";
  return (
    <div className="app-shell">
      <Header
        tab={tab}
        setTab={setTab}
        auth={auth}
        cartCount={cart.length}
        onLogin={beginLogin}
        onLogout={logout}
        onCart={() => {
          void refreshCart()
            .then(() => setCartOpen(true))
            .catch((error) =>
              setNotice({ kind: "error", text: errorText(error) }),
            );
        }}
      />
      <main className="main-content">
        <NoticeBar notice={notice} onClose={() => setNotice(null)} />
        {auth === "loading" ? (
          <div className="welcome-state">
            <span className="spinner" />
            <h2>Подключаем личный кабинет…</h2>
          </div>
        ) : auth === "guest" ? (
          <div className="welcome-card">
            <span className="eyebrow">ЖЕЛЕЗНОДОРОЖНЫЙ СЕРВИС</span>
            <h1>Железные дороги Снежной</h1>
            <p>
              Войдите, чтобы просматривать заказы, управлять пассажирами и
              оформлять билеты.
            </p>
            <button className="primary-button large" onClick={beginLogin}>
              Войти
            </button>
          </div>
        ) : auth === "error" ? (
          <div className="welcome-card">
            <div className="error-mark">!</div>
            <h1>Нет доступа к профилю</h1>
            <p>{authError}</p>
            <button
              className="secondary-button"
              onClick={() => void enterApplication()}
            >
              Повторить
            </button>
          </div>
        ) : tab === "tickets" ? (
          <TicketsPage
            orders={orders}
            loading={ordersLoading}
            error={ordersError}
            onBuy={() => {
              setInitialTickets([]);
              setInitialTrip(null);
              setPurchaseOpen(true);
            }}
            onOpenOrder={(order) => {
              setSelectedOrder(order);
              setPayment(null);
            }}
            onRefresh={() => void refreshOrders()}
          />
        ) : tab === "profile" && profile ? (
          <ProfilePage
            profile={profile}
            passengers={passengers}
            benefits={benefits}
            onPhoneSave={savePhone}
            onPassengerCreate={createPassenger}
            onPassengerEdit={(passenger) => void editPassenger(passenger)}
            onPassengerDelete={(passenger) => void deletePassenger(passenger)}
            phoneSaving={phoneSaving}
          />
        ) : tab === "schedule" ? (
          <>
            <Hero
              title="Расписание"
              subtitle="Расписание путевой службы Фатуи"
            />
            <JourneySearch
              onSelect={(found, trip) => {
                if (found.length) {
                  setInitialTickets(found);
                  setInitialTrip(trip || null);
                  setPurchaseOpen(true);
                }
              }}
            />
          </>
        ) : tab === "routes" ? (
          <>
            <Hero
              title="Маршруты"
              subtitle="Дороги Снежной открыты по воле Царицы"
            />
            <RoutesPage />
          </>
        ) : null}
        <footer className="snow-footer">
          <span>Путевая служба Фатуи</span>
          <span>Под покровительством Её Величества Царицы</span>
        </footer>
      </main>
      {purchaseOpen && (
        <PurchaseDialog
          onCreatePassenger={() => {
            setPurchaseOpen(false);
            setTab("profile");
            createPassenger();
          }}
          initialTickets={initialTickets}
          initialTrip={initialTrip}
          passengers={passengers}
          benefits={benefits}
          onClose={() => setPurchaseOpen(false)}
          onAdded={refreshCart}
        />
      )}
      {cartOpen && (
        <CartDialog
          cart={cart}
          passengers={passengers}
          benefits={benefits}
          onClose={() => setCartOpen(false)}
          onRemoved={refreshCart}
          onCheckout={checkout}
        />
      )}
      {passengerDraft && (
        <PassengerEditor
          error={passengerError}
          draft={passengerDraft}
          documentTypes={documentTypes}
          benefits={benefits}
          saving={passengerSaving}
          onChange={setPassengerDraft}
          onClose={() => setPassengerDraft(null)}
          onSave={(event) => void savePassenger(event)}
        />
      )}
      {selectedOrder && (
        <OrderDialog
          order={selectedOrder}
          payment={payment}
          paymentLoading={paymentLoading}
          onClose={() => setSelectedOrder(null)}
          onRefresh={refreshOrderDetail}
          onPay={pay}
          paymentBusy={paymentBusy}
        />
      )}
      <span className="sr-only" aria-live="polite">
        {pageTitle}
      </span>
    </div>
  );
}
