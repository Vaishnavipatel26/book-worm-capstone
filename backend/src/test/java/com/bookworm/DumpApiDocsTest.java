package com.bookworm;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Temporary: writes the generated OpenAPI document to target/openapi-generated.yaml. */
class DumpApiDocsTest extends AbstractIntegrationTest {

    @Test
    void dump() throws Exception {
        String yaml = mvc.perform(get("/v3/api-docs.yaml")).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        Files.writeString(Path.of("target", "openapi-generated.yaml"), yaml, StandardCharsets.UTF_8);
    }
}
