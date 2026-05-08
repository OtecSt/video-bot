package ru.mephi.videobot.exception;

/**
 * Бизнес-ошибки сервиса, которые должны быть превращены в человекочитаемое
 * сообщение в боте или JSON-ответ в HTTP.
 */
public class DomainException extends RuntimeException {
    public DomainException(String message) { super(message); }
}
