package com.fuzis.tickets.repository;

import com.fuzis.tickets.dto.PriceHistoryResponse;
import com.fuzis.tickets.config.NativeQueries;
import com.fuzis.tickets.config.TupleValues;
import com.fuzis.tickets.entity.PriceHistoryEntity;
import com.fuzis.tickets.util.SortParser.SortPart;

import jakarta.data.repository.Insert;
import jakarta.data.repository.Repository;

import org.hibernate.StatelessSession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository(dataStore = "tickets")
public interface PriceHistoryRepository {
    StatelessSession session();

    @Insert
    PriceHistoryEntity insertEntity(PriceHistoryEntity priceHistory);

    default PriceHistoryResponse insert(long ticketId, BigDecimal basePrice, int discount) {
        PriceHistoryEntity price = new PriceHistoryEntity();
        price.ticketId = ticketId;
        price.basePrice = basePrice;
        price.discount = discount;
        price = insertEntity(price);
        session().refresh(price);
        PriceHistoryResponse response = new PriceHistoryResponse();
        response.setId(price.id);
        response.setTicketId(price.ticketId);
        response.setChangedDate(price.changedDate);
        response.setBasePrice(price.basePrice);
        response.setDiscount(price.discount);
        return response;
    }

    default PriceHistoryResponse findById(long id) {
        String sql =
                "SELECT id, ticket_id, changed_date, base_price, discount FROM price_histories"
                        + " WHERE id = ?";

        return NativeQueries.tuples(session(), sql, List.of(id)).stream()
                .findFirst()
                .map(PriceHistoryRepository::map)
                .orElse(null);
    }

    default Optional<PriceHistoryResponse> latestForTicket(long ticketId) {
        String sql =
                "SELECT id, ticket_id, changed_date, base_price, discount FROM price_histories"
                        + " WHERE ticket_id = ? ORDER BY changed_date DESC, id DESC LIMIT 1";

        return NativeQueries.tuples(session(), sql, List.of(ticketId)).stream()
                .findFirst()
                .map(PriceHistoryRepository::map);
    }

    default long count(
            Long id,
            Long ticketId,
            OffsetDateTime from,
            OffsetDateTime to,
            BigDecimal basePrice,
            Integer discount) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM price_histories WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, id, ticketId, from, to, basePrice, discount);

        return ((Number) NativeQueries.scalar(session(), sql.toString(), params)).longValue();
    }

    default List<PriceHistoryResponse> findPage(
            int size,
            long offset,
            Long id,
            Long ticketId,
            OffsetDateTime from,
            OffsetDateTime to,
            BigDecimal basePrice,
            Integer discount,
            List<SortPart> sorts) {
        StringBuilder sql =
                new StringBuilder(
                        "SELECT id, ticket_id, changed_date, base_price, discount FROM"
                                + " price_histories WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, id, ticketId, from, to, basePrice, discount);
        sql.append(" ORDER BY ")
                .append(
                        sorts.stream()
                                .map(s -> s.expression() + " " + s.direction())
                                .reduce((a, b) -> a + ", " + b)
                                .orElse("changed_date DESC, id DESC"));
        sql.append(" LIMIT ? OFFSET ?");
        params.add(size);
        params.add(offset);

        return NativeQueries.tuples(session(), sql.toString(), params).stream()
                .map(PriceHistoryRepository::map)
                .toList();
    }

    private static void appendFilters(
            StringBuilder sql,
            List<Object> p,
            Long id,
            Long ticketId,
            OffsetDateTime from,
            OffsetDateTime to,
            BigDecimal basePrice,
            Integer discount) {
        if (id != null) {
            sql.append(" AND id = ?");
            p.add(id);
        }
        if (ticketId != null) {
            sql.append(" AND ticket_id = ?");
            p.add(ticketId);
        }
        if (from != null) {
            sql.append(" AND changed_date >= ?");
            p.add(from);
        }
        if (to != null) {
            sql.append(" AND changed_date <= ?");
            p.add(to);
        }
        if (basePrice != null) {
            sql.append(" AND base_price = ?");
            p.add(basePrice);
        }
        if (discount != null) {
            sql.append(" AND discount = ?");
            p.add(discount);
        }
    }

    private static PriceHistoryResponse map(jakarta.persistence.Tuple rs) {
        PriceHistoryResponse r = new PriceHistoryResponse();
        r.setId(TupleValues.longValue(rs, "id"));
        r.setTicketId(TupleValues.longValue(rs, "ticket_id"));
        r.setChangedDate(TupleValues.value(rs, "changed_date", OffsetDateTime.class));
        r.setBasePrice(TupleValues.decimal(rs, "base_price"));
        r.setDiscount(TupleValues.intValue(rs, "discount"));
        return r;
    }
}
