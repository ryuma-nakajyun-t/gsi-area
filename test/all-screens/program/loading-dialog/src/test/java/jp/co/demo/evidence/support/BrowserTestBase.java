package jp.co.demo.evidence.support;

import java.io.IOException;
import java.nio.file.Files;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

/**
 * ブラウザーテストに共通するEdge起動、カーソル表示、キャプチャ機能を提供する。
 */
public abstract class BrowserTestBase {
    /** Playwrightの実行環境。 */
    protected Playwright playwright;
    /** 起動したブラウザー。 */
    protected Browser browser;
    /** テスト用のブラウザーコンテキスト。 */
    protected BrowserContext context;
    /** テストが操作するページ。 */
    protected Page page;

    /**
     * Edgeを起動し、表示サイズやタイムアウトなどの共通設定を適用する。
     *
     * @throws IOException キャプチャ保存先を作成できない場合
     */
    // 事前準備
    @BeforeEach
    protected void startBrowser() throws IOException {
        Files.createDirectories(BrowserTestConfig.capturesDirectory());
        playwright = Playwright.create();

        BrowserType.LaunchOptions launchOptions = new BrowserType.LaunchOptions()
                .setExecutablePath(BrowserTestConfig.browserExecutable())
                .setHeadless(BrowserTestConfig.headless())
                .setSlowMo(BrowserTestConfig.slowMoMillis());
        browser = playwright.chromium().launch(launchOptions);
        context = browser.newContext(new Browser.NewContextOptions()
                .setViewportSize(1280, 800));
        page = context.newPage();
        page.setDefaultTimeout(BrowserTestConfig.timeoutMillis());
        page.addInitScript(visibleCursorScript());
    }

    /**
     * テスト後にページ環境、ブラウザー、Playwrightを順に終了する。
     */
    // 後始末
    @AfterEach
    protected void closeBrowser() {
        if (context != null) {
            context.close();
        }
        if (browser != null) {
            browser.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    /**
     * カーソルが見えるよう、段階を分けて目的位置までマウスを動かす。
     *
     * @param x 移動先の画面上の横位置
     * @param y 移動先の画面上の縦位置
     */
    protected void moveMouseHumanLike(double x, double y) {
        page.mouse().move(200, 540);
        page.mouse().move(280, 520,
                new com.microsoft.playwright.Mouse.MoveOptions().setSteps(5));
        page.mouse().move(x, y,
                new com.microsoft.playwright.Mouse.MoveOptions().setSteps(12));
    }

    /**
     * ページ全体を指定したPNGファイルに保存する。
     *
     * @param filename capturesフォルダー内に保存するファイル名
     */
    protected void saveCapture(String filename) {
        page.screenshot(new Page.ScreenshotOptions()
                .setPath(BrowserTestConfig.capture(filename))
                .setFullPage(true));
    }

    /**
     * マウス位置に追従する赤い円形カーソルをページへ追加するJavaScriptを返す。
     *
     * @return ページ読み込み時に実行するカーソル表示スクリプト
     */
    private String visibleCursorScript() {
        return """
                () => {
                    if (document.querySelector('#browser-test-cursor')) return;
                    const cursor = document.createElement('div');
                    cursor.id = 'browser-test-cursor';
                    Object.assign(cursor.style, {
                        position: 'fixed',
                        width: '18px',
                        height: '18px',
                        border: '3px solid #ff3b30',
                        borderRadius: '50%',
                        boxShadow: '0 0 0 2px #fff',
                        background: 'rgba(255,59,48,.15)',
                        pointerEvents: 'none',
                        zIndex: '2147483647',
                        transform: 'translate(-50%, -50%)',
                        transition: 'left 25ms linear, top 25ms linear'
                    });
                    document.addEventListener('DOMContentLoaded', () => {
                        document.body.appendChild(cursor);
                    }, { once: true });
                    document.addEventListener('mousemove', event => {
                        cursor.style.left = event.clientX + 'px';
                        cursor.style.top = event.clientY + 'px';
                    });
                }
                """;
    }
}

