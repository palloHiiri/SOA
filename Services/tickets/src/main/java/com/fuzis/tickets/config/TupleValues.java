package com.fuzis.tickets.config;

import jakarta.persistence.Tuple;

import java.math.BigDecimal;

/** Typed accessors for PostgreSQL native-query tuple values. */
public final class TupleValues {
    private TupleValues() {}

    public static String string(Tuple row, String alias) {
        Object value = row.get(alias);
        return value == null ? null : value.toString();
    }

    public static long longValue(Tuple row, String alias) {
        Object value = row.get(alias);
        return value == null ? 0 : ((Number) value).longValue();
    }

    public static int intValue(Tuple row, String alias) {
        return (int) longValue(row, alias);
    }

    public static BigDecimal decimal(Tuple row, String alias) {
        Object value = row.get(alias);
        return value == null ? null : new BigDecimal(value.toString());
    }

    public static <T> T value(Tuple row, String alias, Class<T> type) {
        return row.get(alias, type);
    }
}
