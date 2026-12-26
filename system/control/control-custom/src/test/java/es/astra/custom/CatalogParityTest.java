package es.astra.custom;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class CatalogParityTest {
    @Test void theInspectorKnowsThePermissionsOfThisServiceAsGenerated() throws Exception {
        var json = JsonMapper.builder().build();
        var generated = json.readTree(Files.readString(Path.of("../../permissions.json")));
        var embedded = Files.readString(Path.of("../../../decoder.html")).split("let catalog=")[1].split(";")[0];
        assertEquals(generated.required("access"), json.readTree(embedded).required("access"));
    }
}
