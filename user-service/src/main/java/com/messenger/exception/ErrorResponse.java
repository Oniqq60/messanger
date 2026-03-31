package com.messenger.exception;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.Map;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class ErrorResponse {

    //  Уникальный ID ошибки для трейсинга
    private String errorId;

    //  Время возникновения
    private Instant timestamp;

    //  HTTP статус код
    private int status;

    //  Тип ошибки (для программной обработки)
    private String error;

    //  Человекочитаемое сообщение
    private String message;

    //  Детали ошибки (для валидации)
    private Map<String, String> details;

    //  Trace ID для корреляции с логами
    private String traceId;

    //  Путь к документации (опционально)
    private String documentationUrl;
}