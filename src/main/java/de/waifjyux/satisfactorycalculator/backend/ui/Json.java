package de.waifjyux.satisfactorycalculator.backend.ui;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.json.JsonMapper;

// Shared Jackson mapper for all save classes. Compact, without null fields (user 2026-12-03, logistics factories with
// 1000 machines: indented json was 2.2x the size, ~1700 characters per machine; same format, old saves still load)
final class Json {

    static final JsonMapper MAPPER = JsonMapper.builder()
            .changeDefaultPropertyInclusion(incl -> incl.withValueInclusion(JsonInclude.Include.NON_NULL))
            .build();

    static String write(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    static <T> T read(String json, Class<T> type) {
        return MAPPER.readValue(json, type);
    }

    private Json() {
    }

}
