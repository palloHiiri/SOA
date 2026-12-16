import { friendlyMessage, fieldMessage } from "./errors";
export class ApiError extends Error {
  status: number;
  fieldErrors?: { field?: string; message?: string }[];

  constructor(
    message: string,
    status: number,
    fieldErrors?: { field?: string; message?: string }[],
  ) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers);
  if (options.body && !headers.has("Content-Type"))
    headers.set("Content-Type", "application/json");
  headers.set("Accept", "application/json");

  let response: Response;
  try {
    response = await fetch(path, {
      ...options,
      headers,
      credentials: "same-origin",
      cache: "no-store",
      redirect: "manual",
    });
  } catch {
    throw new ApiError(
      "Не удалось связаться с сервисом. Проверьте соединение и попробуйте ещё раз.",
      0,
    );
  }

  if (response.type === "opaqueredirect" || response.status === 401) {
    if (typeof window !== "undefined") {
      window.dispatchEvent(new Event("railbooking:unauthorized"));
    }
    throw new ApiError("Войдите в аккаунт, чтобы продолжить.", 401);
  }

  if (!response.ok) {
    let payload: unknown;
    try {
      payload = await response.json();
    } catch {
      payload = undefined;
    }
    const data = payload as
      | {
          message?: string;
          detail?: string;
          errors?: { field?: string; message?: string }[];
        }
      | undefined;
    const message = friendlyMessage(
      data?.message || data?.detail,
      response.status,
    );
    throw new ApiError(
      message,
      response.status,
      data?.errors?.map((error) => ({
        ...error,
        message: fieldMessage(error.message),
      })),
    );
  }

  if (response.status === 204) return undefined as T;
  const body = await response.text();
  try {
    return body ? (JSON.parse(body) as T) : (undefined as T);
  } catch {
    throw new ApiError(
      "Не удалось прочитать ответ. Обновите страницу и попробуйте снова.",
      502,
    );
  }
}

const json = (
  method: string,
  body?: unknown,
  headers?: Record<string, string>,
): RequestInit => ({
  method,
  body: body === undefined ? undefined : JSON.stringify(body),
  headers,
});

export type ClientProfile = {
  id: number;
  phone: string | null;
  createdAt: string;
  updatedAt: string;
};
export type BenefitType = {
  id: number;
  code: string;
  name: string;
  description: string | null;
};
export type JsonSchema = {
  type?: string;
  title?: string;
  description?: string;
  required?: string[];
  properties?: Record<
    string,
    {
      type?: string;
      title?: string;
      description?: string;
      pattern?: string;
      format?: string;
      minLength?: number;
      maxLength?: number;
    }
  >;
};
export type DocumentType = {
  id: number;
  code: string;
  name: string;
  schema: JsonSchema;
};
export type Passenger = {
  id: number;
  firstName: string;
  lastName: string;
  hasNoPatronymic: boolean;
  patronymic: string | null;
  dateOfBirth: string;
  benefitId: number | null;
  createdAt: string;
  updatedAt: string;
};
export type PassengerDocument = {
  documentTypeId: number;
  documentTypeCode: string;
  documentTypeName: string;
  documentData: Record<string, string>;
};
export type Ticket = {
  ticketId: string;
  tripId: number;
  carriageId: number;
  carriageSeatId: number;
  ticketType: { ticketTypeId: number; code: string; name: string };
  createdAt: string;
};
export type TicketPrice = {
  ticketId: string;
  basePrice: number;
  ticketTypeCoefficient: number;
  benefitTypeCoefficient: number;
  finalPrice: number;
  currency: string;
  ratePlanId: number;
  ratePlanVersion: number;
};
export type CartItem = {
  cartItemId: string;
  ticketId: string;
  passengerId: number;
  createdAt: string;
};
export type AvailabilityResult = {
  ticketId: string;
  exists: boolean;
  bookingState: "FREE" | "LOCKED" | "BOOKED" | string;
  available: boolean;
};
export type OrderItem = {
  ticketId: string;
  tripId: number | null;
  carriageId: number | null;
  carriageSeatId: number | null;
  ticketTypeCode: string | null;
  ticketTypeName: string | null;
  price: number;
  currencyCode: string;
};
export type Order = {
  orderId: string;
  status: string;
  fulfillmentStatus: string;
  totalAmount: number;
  currencyCode: string;
  createdAt: string;
  updatedAt: string;
  failureCode: string | null;
  failureDescription: string | null;
  paymentSessionId: string | null;
  items: OrderItem[];
};
export type OrderPage = {
  orders: Order[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};
export type PaymentSession = {
  paymentSessionId: string;
  orderId: string;
  amount: number;
  currencyCode: string;
  status: string;
  expiresAt: string;
  attemptStatus: string | null;
};

export type Station = { id: number; name: string; city: string };
export type Route = {
  id: number;
  name: string;
  originId: number;
  destinationId: number;
};
export type Trip = {
  id: number;
  routeId: number;
  trainId: number;
  departure: string;
  arrival: string;
};
export type Journey = { trip: Trip; tickets: Ticket[] };

export const api = {
  stations: () => request<Station[]>("/api/v1/schedule/stations"),
  routes: () => request<Route[]>("/api/v1/schedule/routes"),
  search: (originId: string, destinationId: string, date: string) =>
    request<Journey[]>(
      `/api/v1/tickets/search?${new URLSearchParams({ originId, destinationId, date })}`,
    ),
  profile: () => request<ClientProfile>("/api/v1/clients/me"),
  createProfile: () =>
    request<ClientProfile>("/api/v1/clients/me", json("POST")),
  updatePhone: (phone: string | null) =>
    request<ClientProfile>("/api/v1/clients/me", json("PATCH", { phone })),
  passengers: () => request<Passenger[]>("/api/v1/clients/me/passengers"),
  passengerDocument: (id: number) =>
    request<PassengerDocument>(`/api/v1/clients/me/passengers/${id}/document`),
  createPassenger: (body: unknown) =>
    request<Passenger>("/api/v1/clients/me/passengers", json("POST", body)),
  updatePassenger: (id: number, body: unknown) =>
    request<Passenger>(
      `/api/v1/clients/me/passengers/${id}`,
      json("PATCH", body),
    ),
  replacePassengerDocument: (id: number, body: unknown) =>
    request<PassengerDocument>(
      `/api/v1/clients/me/passengers/${id}/document`,
      json("PUT", body),
    ),
  deletePassenger: (id: number) =>
    request<void>(`/api/v1/clients/me/passengers/${id}`, { method: "DELETE" }),
  documentTypes: () => request<DocumentType[]>("/api/v1/document-types"),
  benefitTypes: () => request<BenefitType[]>("/api/v1/benefit-types"),
  cart: () => request<CartItem[]>("/api/v1/clients/me/cart"),
  addCartItem: (ticketId: string, passengerId: number) =>
    request<CartItem>(
      "/api/v1/clients/me/cart/items",
      json("POST", { ticketId, passengerId }),
    ),
  removeCartItem: (id: string) =>
    request<void>(`/api/v1/clients/me/cart/items/${id}`, { method: "DELETE" }),
  ticketsByCarriage: (tripId: number, carriageId: number) =>
    request<Ticket[]>(
      `/api/v1/tickets?tripId=${tripId}&carriageId=${carriageId}`,
    ),
  ticket: (id: string) => request<Ticket>(`/api/v1/tickets/${id}`),
  availability: (ticketIds: string[]) =>
    request<{ results: AvailabilityResult[] }>(
      "/api/v1/bookings/availability-checks/batch",
      json("POST", { ticketIds }),
    ),
  rate: (items: { ticketId: string; benefitType?: string }[]) =>
    request<{ currency: string; totalPrice: number; items: TicketPrice[] }>(
      "/api/v1/rating/calculate/bulk",
      json("POST", { items }),
    ),
  orders: (page = 0, size = 50) =>
    request<OrderPage>(`/api/v1/orders?page=${page}&size=${size}`),
  order: (id: string) => request<Order>(`/api/v1/orders/${id}`),
  createOrder: (cartItemIds: string[], key: string) =>
    request<Order>(
      "/api/v1/orders",
      json("POST", { cartItemIds }, { "Idempotency-Key": key }),
    ),
  paymentByOrder: (id: string) =>
    request<PaymentSession>(`/api/v1/payments/sessions/by-order/${id}`),
  payment: (id: string) =>
    request<PaymentSession>(`/api/v1/payments/sessions/${id}`),
  paymentAttempt: (id: string, outcome: "SUCCESS" | "FAILURE", key: string) =>
    request<PaymentSession>(
      `/api/v1/payments/sessions/${id}/attempts`,
      json("POST", { outcome }, { "Idempotency-Key": key }),
    ),
};
