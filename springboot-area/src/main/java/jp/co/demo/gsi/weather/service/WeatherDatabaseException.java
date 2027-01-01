package jp.co.demo.gsi.weather.service;

/**
 * 気象データ用MySQLへの登録または検索に失敗したことを示す例外。
 */
public class WeatherDatabaseException extends RuntimeException {

    /**
     * ユーザー向けのエラーメッセージと発生元の例外を指定して初期化する。
     *
     * @param message 気象データのDB処理に関するエラー内容
     * @param cause この例外の発生原因となったSQL例外
     */
    public WeatherDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}

