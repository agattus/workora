package com.workora.workforce.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;

import java.io.IOException;

@JsonDeserialize(using = PatchValue.Deserializer.class)
public final class PatchValue<T> {

    private static final PatchValue<?> ABSENT = new PatchValue<>(false, null);

    private final boolean present;
    private final T value;

    private PatchValue(boolean present, T value) {
        this.present = present;
        this.value = value;
    }

    @SuppressWarnings("unchecked")
    public static <T> PatchValue<T> absent() {
        return (PatchValue<T>) ABSENT;
    }

    public static <T> PatchValue<T> of(T value) {
        return new PatchValue<>(true, value);
    }

    public boolean isPresent() {
        return present;
    }

    public T value() {
        return value;
    }

    public static final class Deserializer extends JsonDeserializer<PatchValue<?>> implements ContextualDeserializer {

        private JavaType valueType;

        @Override
        public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property) {
            JavaType wrapper = property != null ? property.getType() : ctxt.getContextualType();
            Deserializer deserializer = new Deserializer();
            if (wrapper != null && wrapper.containedTypeCount() > 0) {
                deserializer.valueType = wrapper.containedType(0);
            }
            return deserializer;
        }

        @Override
        public PatchValue<?> getNullValue(DeserializationContext ctxt) {
            return PatchValue.of(null);
        }

        @Override
        public PatchValue<?> getAbsentValue(DeserializationContext ctxt) {
            return PatchValue.absent();
        }

        @Override
        public PatchValue<?> deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_NULL)) {
                return PatchValue.of(null);
            }
            Object parsed = valueType == null ? parser.readValueAs(Object.class) : ctxt.readValue(parser, valueType);
            return PatchValue.of(parsed);
        }
    }
}
