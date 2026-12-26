package io.mateu.modux.permissions;

import java.util.*;

/** The wire format of a set of permissions: bit n of the catalog is bit n of a little-endian byte string, in base64url without padding. */
public final class PermissionBits {
    /** 8192 characters are 49,152 permissions: longer than any catalog, short enough to decode without thinking. */
    static final int MAX_LENGTH = 8192;

    private PermissionBits() {}

    public static String encode(PermissionCatalog.Context context, Collection<String> permissions) {
        var bits = new BitSet();
        permissions.forEach(name -> {
            int bit = context.bitOf(name);
            if (bit >= 0) bits.set(bit);
        });
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bits.toByteArray());
    }

    /** The active permissions; bits the catalog retired or does not know grant nothing. */
    public static Set<String> decode(PermissionCatalog.Context context, Object value) {
        var bits = bits(value);
        var names = new TreeSet<String>();
        for (int bit = bits.nextSetBit(0); bit >= 0 && bit < context.bits().size(); bit = bits.nextSetBit(bit + 1))
            if (context.bits().get(bit) != null) names.add(context.bits().get(bit));
        return names;
    }

    static BitSet bits(Object value) {
        if (!(value instanceof String text) || text.length() > MAX_LENGTH) return new BitSet();
        try {
            return BitSet.valueOf(Base64.getUrlDecoder().decode(text));
        } catch (IllegalArgumentException notBase64) {
            return new BitSet();
        }
    }
}
