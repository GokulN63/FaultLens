package com.faultlensAI.faultlens.exception;

import java.util.Map;

public record ApiError(

        int status,

        String error,

        String message,

        String path,

        Map<String, String> fieldErrors

) {

    public ApiError {
        fieldErrors = Map.copyOf(fieldErrors);
    }
}