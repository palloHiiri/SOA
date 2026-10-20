package com.fuzis.tickets.repository;

import com.fuzis.tickets.config.NativeQueries;
import com.fuzis.tickets.config.TupleValues;
import com.fuzis.tickets.dto.VenueResponse;
import com.fuzis.tickets.entity.VenueEntity;
import com.fuzis.tickets.exception.ApiException;
import com.fuzis.tickets.util.SortParser.SortPart;

import jakarta.data.repository.Insert;
import jakarta.data.repository.Repository;

import org.hibernate.LockMode;
import org.hibernate.StatelessSession;

import java.util.ArrayList;
import java.util.List;

@Repository(dataStore = "tickets")
public interface VenueRepository {
    StatelessSession session();

    @Insert
    VenueEntity insertEntity(VenueEntity venue);

    default VenueRecord findById(long id) {
        return findById(id, false);
    }

    default VenueRecord findById(long id, boolean forUpdate) {
        VenueEntity venue =
                forUpdate
                        ? session().get(VenueEntity.class, id, LockMode.PESSIMISTIC_WRITE)
                        : session().get(VenueEntity.class, id);
        return venue == null ? null : new VenueRecord(venue.id, venue.name, venue.trainSetId);
    }

    default VenueRecord findForUpdate(long id) {
        return findById(id, true);
    }

    default long insert(String name, int trainSetId) {
        VenueEntity venue = new VenueEntity();
        venue.name = name;
        venue.trainSetId = trainSetId;
        return insertEntity(venue).id;
    }

    default void update(long id, String name, int trainSetId) {
        VenueEntity venue = session().get(VenueEntity.class, id, LockMode.PESSIMISTIC_WRITE);
        if (venue == null) throw ApiException.notFound("Venue not found");
        venue.name = name;
        venue.trainSetId = trainSetId;
        session().update(venue);
    }

    default void delete(long id) {
        VenueEntity venue = session().get(VenueEntity.class, id, LockMode.PESSIMISTIC_WRITE);
        if (venue == null) throw ApiException.notFound("Venue not found");
        session().delete(venue);
    }

    default long count(String name, Integer trainSetId, Long id) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM venues WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, name, trainSetId, id);
        return ((Number) NativeQueries.scalar(session(), sql.toString(), params)).longValue();
    }

    default List<VenueResponse> findPage(
            int page,
            int size,
            long offset,
            String name,
            Integer trainSetId,
            Long id,
            List<SortPart> sorts) {
        StringBuilder sql =
                new StringBuilder("SELECT id, name, train_set_id FROM venues WHERE 1=1");
        List<Object> params = new ArrayList<>();
        appendFilters(sql, params, name, trainSetId, id);
        sql.append(" ORDER BY ")
                .append(
                        sorts.stream()
                                .map(s -> s.expression() + " " + s.direction())
                                .reduce((a, b) -> a + ", " + b)
                                .orElse("id ASC"));
        sql.append(" LIMIT ? OFFSET ?");
        params.add(size);
        params.add(offset);

        return NativeQueries.tuples(session(), sql.toString(), params).stream()
                .map(VenueRepository::mapResponse)
                .toList();
    }

    private static void appendFilters(
            StringBuilder sql, List<Object> params, String name, Integer trainSetId, Long id) {
        if (id != null) {
            sql.append(" AND id = ?");
            params.add(id);
        }
        if (name != null) {
            sql.append(" AND name = ?");
            params.add(name);
        }
        if (trainSetId != null) {
            sql.append(" AND train_set_id = ?");
            params.add(trainSetId);
        }
    }

    private static VenueResponse mapResponse(jakarta.persistence.Tuple row) {
        VenueResponse response = new VenueResponse();
        response.setId(TupleValues.longValue(row, "id"));
        response.setName(TupleValues.string(row, "name"));
        response.setTrainSetId(TupleValues.intValue(row, "train_set_id"));
        return response;
    }

    record VenueRecord(long id, String name, int trainSetId) {}
}
