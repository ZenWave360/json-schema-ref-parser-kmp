package io.zenwave360.jsonrefparser;

import static org.junit.Assert.assertEquals;

import java.util.Map;
import org.junit.Test;

public class SchemaTextJavaTest {

    @Test
    public void parseIsStaticFromJava() {
        Map<?, ?> root = (Map<?, ?>) SchemaText.parse("a: 1");
        assertEquals(1L, root.get("a"));
        assertEquals("memory://m.yml", SchemaText.parseDocument("a: 1", "memory://m.yml").getLocations().get("/a").getFile());
    }
}
