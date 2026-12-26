package es.astra.custom;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CatalogParityTest {
    @Test void allConsumersShareBitPositionsAndVersions() throws Exception {
        Path root=Path.of("../../..");
        var json=new ObjectMapper();
        var publicCatalog=json.readTree(Files.readString(root.resolve("integrations/src/main/resources/permissions.json")));
        var html=Files.readString(root.resolve("decoder.html"));
        var embedded=html.split("const catalog=")[1].split(";")[0];
        assertEquals(publicCatalog,json.readTree(embedded));
        assertEquals(Catalog.versions.size(),publicCatalog.size());
        for(var area:Catalog.versions.entrySet()) {
            var entry=publicCatalog.required(area.getKey());
            assertEquals(area.getValue(),entry.required("v").asInt());
            var bits=entry.required("bits");
            assertEquals(Catalog.data.stream().filter(e->e.context().equals(area.getKey())).count(),bits.size());
            for(var item:Catalog.data) if(item.context().equals(area.getKey())) {
                var bit=bits.required(item.bit());
                if (item.active()) assertEquals(item.permission(),bit.asText());
                else assertTrue(bit.isNull());
            }
        }
    }
}
