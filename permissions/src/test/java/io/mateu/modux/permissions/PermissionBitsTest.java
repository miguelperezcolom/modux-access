package io.mateu.modux.permissions;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PermissionBitsTest {
    private final PermissionCatalog.Context sales = new PermissionCatalog.Context(2, Arrays.asList("orders.view", null, "orders.cancel"));

    @Test void theWireFormatIsLittleEndianBase64UrlWithoutPadding() {
        assertEquals("BA", PermissionBits.encode(sales, Set.of("orders.cancel")));
        assertEquals("BQ", PermissionBits.encode(sales, Set.of("orders.cancel", "orders.view")));
        assertEquals("", PermissionBits.encode(sales, Set.of()));
    }

    @Test void moreThan53PermissionsRoundTrip() {
        var names = IntStream.range(0, 65).mapToObj(i -> "p.n" + i).toList();
        var many = new PermissionCatalog.Context(1, names);
        assertEquals(Set.copyOf(names), PermissionBits.decode(many, PermissionBits.encode(many, names)));
        assertEquals("AAAAAAAAAAAB", PermissionBits.encode(many, Set.of("p.n64")));
        assertEquals(Set.of("p.n64"), PermissionBits.decode(many, "AAAAAAAAAAAB"));
    }

    @Test void retiredUnknownAndUnreadableBitsGrantNothing() {
        assertEquals(Set.of(), PermissionBits.decode(sales, "Ag"));                 // bit 1, retired
        assertEquals(Set.of("orders.view"), PermissionBits.decode(sales, "CQ"));    // bits 0 and 3, unknown
        assertEquals("", PermissionBits.encode(sales, Set.of("orders.legacy")));
        for (var bad : new Object[] {null, 4, "not base64!", "A".repeat(9000)}) assertEquals(Set.of(), PermissionBits.decode(sales, bad));
    }

    @Test void aBitNeverChangesOwner() {
        var reused = new PermissionCatalog.Context(3, List.of("orders.view", "orders.refund", "orders.cancel"));
        var swapped = new PermissionCatalog.Context(3, Arrays.asList("orders.cancel", null, "orders.view"));
        var shorter = new PermissionCatalog.Context(3, List.of("orders.view"));
        var sameVersion = new PermissionCatalog.Context(2, Arrays.asList("orders.view", null, "orders.cancel", "orders.refund"));
        for (var wrong : List.of(reused, swapped, shorter, sameVersion)) assertFalse(PermissionCatalog.changesOfOwner(sales, wrong).isEmpty());
        var grown = new PermissionCatalog.Context(3, Arrays.asList(null, null, "orders.cancel", "orders.refund"));
        assertEquals(List.of(), PermissionCatalog.changesOfOwner(sales, grown));
    }

    @Test void independentlyDeployedContextsAddUpAndConflictsAreRefused() {
        var one = new PermissionCatalog(Map.of("sales", sales));
        var both = one.with(new PermissionCatalog(Map.of("stock", new PermissionCatalog.Context(1, List.of("stock.view")))));
        assertEquals(Set.of("sales", "stock"), both.contexts().keySet());
        var conflict = new PermissionCatalog(Map.of("sales", new PermissionCatalog.Context(3, List.of("orders.refund"))));
        assertThrows(IllegalArgumentException.class, () -> both.with(conflict));
    }
}
