package com.fuzis.tickets.repository;

import com.fuzis.tickets.config.NativeQueries;
import com.fuzis.tickets.config.TupleValues;

import jakarta.data.repository.Repository;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;

import org.hibernate.StatelessSession;

import java.util.List;
import java.util.Optional;

@Repository(dataStore = "tickets")
public interface CdcRepository {
    StatelessSession session();

    @Transactional(TxType.REQUIRES_NEW)
    default void insertSnapshot(int trainSetId, String data, long version) {
        String sql =
                "INSERT INTO train_set_cdc (train_set_id, data, version) VALUES (?, CAST(? AS jsonb), ?)"
                        + " ON CONFLICT DO NOTHING";
        NativeQueries.execute(session(), sql, List.of(trainSetId, data, version));
    }

    default Optional<CdcSnapshot> findLatest(int trainSetId) {
        String sql =
                "SELECT train_set_id, data::text AS data, version FROM train_set_cdc WHERE"
                        + " train_set_id = ? ORDER BY version DESC LIMIT 1";
        return NativeQueries.tuples(session(), sql, List.of(trainSetId)).stream()
                .findFirst()
                .map(
                        row ->
                                new CdcSnapshot(
                                        TupleValues.intValue(row, "train_set_id"),
                                        TupleValues.string(row, "data"),
                                        TupleValues.longValue(row, "version")));
    }

    record CdcSnapshot(int trainSetId, String data, long version) {}
}
