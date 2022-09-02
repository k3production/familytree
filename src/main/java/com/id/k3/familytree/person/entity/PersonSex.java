package com.id.k3.familytree.person.entity;

import java.util.HashMap;
import java.util.Map;

public enum PersonSex {
    MALE("M"),
    FEMALE("F");

    private String symbol;

    private static class Holder {
        static Map<String, PersonSex> MAP = new HashMap<>();
    }

    PersonSex(String s) {
        Holder.MAP.put(s, this);
    }

    public static PersonSex findBySymbol(String symbol) {
        PersonSex t = Holder.MAP.get(symbol);
        if(t == null) {
            throw new IllegalStateException(String.format("Unsupported type %s.", symbol));
        }
        return t;
    }
}
