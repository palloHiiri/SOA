import type { Order, OrderPage } from "./api";
export async function loadOrders(
  fetchPage: (page: number, size: number) => Promise<OrderPage>,
): Promise<Order[]> {
  const first = await fetchPage(0, 100);
  const all = [...first.orders];
  for (let page = 1; page < first.totalPages; page += 4) {
    const pages = await Promise.all(
      Array.from({ length: Math.min(4, first.totalPages - page) }, (_, index) =>
        fetchPage(page + index, 100),
      ),
    );
    all.push(...pages.flatMap((result) => result.orders));
  }
  return [...new Map(all.map((order) => [order.orderId, order])).values()];
}
