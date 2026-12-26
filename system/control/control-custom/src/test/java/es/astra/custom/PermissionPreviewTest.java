package es.astra.custom;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

class PermissionPreviewTest {
    @TestFactory
    List<DynamicTest> portableExamples() throws Exception {
        var mapper = JsonMapper.builder().build();
        var tests = new ArrayList<DynamicTest>();
        try (var input = getClass().getResourceAsStream("/explain.json")) {
            assertNotNull(input);
            var spec = mapper.readTree(input);
            assertEquals("access.explain.preview.v1", spec.required("contract").asString());
            var fixtures = new LinkedHashMap<String, PermissionPreview.Path>();
            for (var entry : spec.required("fixtures").properties()) {
                fixtures.put(entry.getKey(), mapper.treeToValue(entry.getValue(), PermissionPreview.Path.class));
            }
            for (var example : spec.required("examples")) {
                tests.add(dynamicTest(example.required("id").asString(), () -> {
                    var given = new ArrayList<PermissionPreview.Path>();
                    for (var key : example.required("given")) given.add(fixtures.get(key.asString()));
                    var query = example.required("when");
                    var scope = query.has("scope") ? query.get("scope").asString() : null;
                    var excluded = query.has("exclude") ? Long.toString(query.get("exclude").asLong()) : null;
                    var actual = PermissionPreview.evaluate(given, scope, excluded);
                    var expected = example.required("expect");
                    var paths = new ArrayList<PermissionPreview.Path>();
                    for (var key : expected.required("paths")) paths.add(fixtures.get(key.asString()));
                    var status = switch (expected.required("status").asString()) {
                        case "ok" -> PermissionPreview.Status.OK;
                        case "not-applicable" -> PermissionPreview.Status.NOT_APPLICABLE;
                        default -> throw new AssertionError("Unknown preview status");
                    };
                    assertEquals(new PermissionPreview(status, paths), actual);
                }));
            }
        }
        assertEquals(8, tests.size());
        return tests;
    }

    @Test
    void preservesExistingPresentationAndBlankOverview() {
        var path = new PermissionPreview.Path(1, "orders.cancel", "Supervisor", null, "store:palma");
        var paths = List.of(path);
        assertEquals("Effective permissions — orders.cancel in store:palma via Supervisor directly (#1)",
                DefaultExplainSteps.describe(paths, " ", ""));
        assertEquals("Remaining without #1 — none", DefaultExplainSteps.describe(paths, "store:palma", "1"));
        assertEquals("That assignment does not apply here.", DefaultExplainSteps.describe(paths, "store:ibiza", "1"));
    }
}
