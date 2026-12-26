package es.astra.custom;

import java.util.*;

final class Bits {
    static String encode(Collection<Catalog.Entry> catalog, String context, Set<String> names) {
        BitSet bits=new BitSet();
        for (var entry:catalog)
            if (entry.active() && context.equals(entry.context()) && names.contains(entry.permission()))
                bits.set(entry.bit());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bits.toByteArray());
    }

    static Set<String> decode(Collection<Catalog.Entry> catalog, String context, String value) {
        BitSet bits=BitSet.valueOf(Base64.getUrlDecoder().decode(value));
        Set<String> result=new TreeSet<>();
        for (var entry:catalog)
            if (entry.active() && context.equals(entry.context()) && bits.get(entry.bit()))
                result.add(entry.permission());
        return result;
    }
}
