package es.astra.custom;

import java.util.List;

final class Catalog {
    static final java.util.Map<String,Integer> versions=java.util.Map.of("access",1,"sales",2,"warehouse",1);
    record Entry(String context, int bit, String permission, boolean active) {}
    static final List<Entry> data = List.of(
        new Entry("access", 0, "access.administer", true),
        new Entry("sales", 0, "orders.view", true),
        new Entry("sales", 1, "orders.legacy", false),
        new Entry("sales", 2, "orders.cancel", true),
        new Entry("warehouse", 0, "stock.view", true));
    static List<String> available() {
        return data.stream().filter(Entry::active).map(Entry::permission).toList();
    }
}
