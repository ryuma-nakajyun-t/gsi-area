package jp.co.demo.gsi.service;

public class WeatherDatabaseException extends RuntimeException {

    /**
     * インスタンスを初期化する。
     */
    public WeatherDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}

