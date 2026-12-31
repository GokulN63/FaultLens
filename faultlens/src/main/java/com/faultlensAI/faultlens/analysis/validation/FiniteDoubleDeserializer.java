package com.faultlensAI.faultlens.analysis.validation;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

public final class FiniteDoubleDeserializer
        extends ValueDeserializer<Double> {

    @Override
    public Double deserialize(
            JsonParser parser,
            DeserializationContext context) {

        // Accept only JSON numbers.
        if (!parser.currentToken().isNumeric()) {
            return context.reportInputMismatch(
                    Double.class,
                    "Expected a JSON number"
            );
        }

        double value = parser.getDoubleValue();

        // Reject NaN and positive or negative infinity.
        if (!Double.isFinite(value)) {
            return context.reportInputMismatch(
                    Double.class,
                    "Value must be a finite number"
            );
        }

        // Treat negative zero as ordinary zero.
        return value == 0.0 ? 0.0 : value;
    }
}