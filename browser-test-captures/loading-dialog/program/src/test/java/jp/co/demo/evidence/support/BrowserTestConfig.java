package jp.co.demo.evidence.support;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Properties;

/**
 * ブラウザーテストのURL、Edge設定、待ち時間、保存先を読み込んで提供する。
 */
public final class BrowserTestConfig {
    /** browser-test.propertiesから読み込んだ既定値。 */
    private static final Properties PROPERTIES = loadProperties();
    /** evidence.rootで指定できるテスト一式のルートフォルダー。 */
    private static final Path PROJECT_ROOT = Paths.get(
            System.getProperty("evidence.root",
                    "C:/git/gsi-area/browser-test-captures/loading-dialog"));

    /**
     * インスタンス化を禁止する。
     */
    private BrowserTestConfig() {
    }

    /**
     * ブラウザーテストの開始URLを返す。
     *
     * @return 設定されたベースURL
     */
    public static String baseUrl() {
        return value("baseUrl");
    }

    /**
     * 起動するブラウザー実行ファイルのパスを返す。
     *
     * @return Edge実行ファイルのパス
     */
    public static Path browserExecutable() {
        return Paths.get(value("browserExecutable"));
    }

    /**
     * ブラウザーを画面表示するかどうかを返す。
     *
     * @return trueならヘッドレス、falseなら画面表示
     */
    public static boolean headless() {
        return Boolean.parseBoolean(value("headless"));
    }

    /**
     * 操作をゆっくり見せるためのPlaywright待ち時間を返す。
     *
     * @return 各ブラウザー操作に加えるミリ秒
     */
    public static double slowMoMillis() {
        return Double.parseDouble(value("slowMoMillis"));
    }

    /**
     * ページ遷移に加えるネットワーク遅延を返す。
     *
     * @return 遅延ミリ秒
     */
    public static int navigationDelayMillis() {
        return Integer.parseInt(value("navigationDelayMillis"));
    }

    /**
     * ダイアログ表示までの待ち時間を返す。
     *
     * @return 表示遅延ミリ秒
     */
    public static int loadingDelayMillis() {
        return Integer.parseInt(value("loadingDelayMillis"));
    }

    /**
     * ブラウザー操作の既定タイムアウトを返す。
     *
     * @return タイムアウトミリ秒
     */
    public static double timeoutMillis() {
        return Double.parseDouble(value("timeoutMillis"));
    }

    /**
     * キャプチャ保存用フォルダーのパスを返す。
     *
     * @return プロジェクト配下のcapturesフォルダー
     */
    public static Path capturesDirectory() {
        return PROJECT_ROOT.resolve("captures");
    }

    /**
     * capturesフォルダー内のファイルパスを作る。
     *
     * @param filename 保存するファイル名
     * @return キャプチャファイルのパス
     */
    public static Path capture(String filename) {
        return capturesDirectory().resolve(LocalDate.now() + "-" + filename);
    }

    /**
     * JVMシステムプロパティを優先し、なければpropertiesの値を返す。
     *
     * @param key 設定キー
     * @return 設定された値
     */
    private static String value(String key) {
        return System.getProperty(key, PROPERTIES.getProperty(key));
    }

    /**
     * クラスパス上のbrowser-test.propertiesを読み込む。
     *
     * @return 読み込んだ設定
     * @throws IllegalStateException ファイルがない、または読み込めない場合
     */
    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream stream = BrowserTestConfig.class.getResourceAsStream(
                "/browser-test.properties")) {
            if (stream == null) {
                throw new IllegalStateException("browser-test.properties was not found");
            }
            properties.load(stream);
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load browser-test.properties", exception);
        }
    }
}
