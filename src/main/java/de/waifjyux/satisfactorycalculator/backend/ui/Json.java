package de.waifjyux.satisfactorycalculator.backend.ui;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

// Shared Jackson mapper for all save classes
final class Json {

    static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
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
