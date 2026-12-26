package es.astra.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;

import es.astra.custom.Withdrawal.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class WithdrawalTest {
    private static Path path(String permission, String scope, String team, boolean withdrawn) {
        return new Path("casey@example.test", permission, scope, "Supervisor", team, withdrawn);
    }

    @Test
    void tellsWhatIsKeptAndThroughWhat() {
        assertEquals("casey@example.test loses nothing. Keeps sales:orders.cancel in store:palma (Supervisor, through Afternoon).",
                Withdrawal.describe(List.of(path("sales:orders.cancel", "store:palma", null, true), path("sales:orders.cancel", "store:palma", "Afternoon", false))));
    }

    @Test
    void aGrantElsewhereDoesNotCoverThisStoreAndOneForEveryStoreDoes() {
        var lost = path("sales:orders.cancel", "store:palma", null, true);
        assertEquals("casey@example.test loses sales:orders.cancel in store:palma.",
                Withdrawal.describe(List.of(lost, path("sales:orders.cancel", "store:ibiza", null, false))));
        assertEquals("casey@example.test loses nothing. Keeps sales:orders.cancel in store:palma (Supervisor, directly).",
                Withdrawal.describe(List.of(lost, path("sales:orders.cancel", "*", null, false))));
        // and what is left in one store is not what was given everywhere
        assertEquals("casey@example.test loses sales:orders.cancel everywhere.",
                Withdrawal.describe(List.of(path("sales:orders.cancel", "*", null, true), lost.withdrawn() ? path("sales:orders.cancel", "store:palma", null, false) : lost)));
    }

    @Test
    void aBigTeamIsCountedRatherThanListed() {
        var many = IntStream.range(0, 7).mapToObj(i -> new Path("p" + i + "@example.test", "a:b", "*", "R", "T", true)).toList();
        assertEquals(true, Withdrawal.describe(many).endsWith("And 2 more people have permissions through it."));
        assertEquals("Nobody has a permission through it today.", Withdrawal.describe(List.of()));
    }
}
