package jp.co.demo.gsi.service;

public class WeatherDatabaseException extends RuntimeException {

    public WeatherDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
