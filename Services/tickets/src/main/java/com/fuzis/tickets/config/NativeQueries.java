package com.fuzis.tickets.config;

import jakarta.persistence.Tuple;

import org.hibernate.StatelessSession;
import org.hibernate.query.NativeQuery;

import java.util.List;

/** Native SQL helpers for Jakarta Data repository default methods. */
public final class NativeQueries {
    private NativeQueries() {}

    public static List<Tuple> tuples(StatelessSession session, String sql, List<?> parameters) {
        NativeQuery<Tuple> query = session.createNativeQuery(numberParameters(sql), Tuple.class);
        bind(query, parameters);
        return query.getResultList();
    }

    public static Object scalar(StatelessSession session, String sql, List<?> parameters) {
        NativeQuery<?> query = session.createNativeQuery(numberParameters(sql));
        bind(query, parameters);
        return query.getSingleResult();
    }

    public static int execute(StatelessSession session, String sql, List<?> parameters) {
        NativeQuery<?> query = session.createNativeQuery(numberParameters(sql));
        bind(query, parameters);
        return query.executeUpdate();
    }

    private static void bind(NativeQuery<?> query, List<?> parameters) {
        for (int index = 0; index < parameters.size(); index++) {
            query.setParameter(index + 1, parameters.get(index));
        }
    }

    private static String numberParameters(String sql) {
        StringBuilder result = new StringBuilder(sql.length() + 8);
        boolean quoted = false;
        int position = 0;
        for (int index = 0; index < sql.length(); index++) {
            char value = sql.charAt(index);
            if (value == '\'') quoted = !quoted;
            if (value == '?' && !quoted) result.append('?').append(++position);
            else result.append(value);
        }
        return result.toString();
    }
}
