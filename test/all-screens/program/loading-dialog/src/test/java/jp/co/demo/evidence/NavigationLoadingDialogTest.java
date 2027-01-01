package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.LoadState;
import com.google.gson.JsonObject;

import jp.co.demo.evidence.support.BrowserTestBase;
import jp.co.demo.evidence.support.BrowserTestConfig;

/**
 * 実ブラウザーでローディングダイアログの遅延表示と遷移後の終了を確認する。
 */
class NavigationLoadingDialogTest extends BrowserTestBase {
        /**
         * 500ms未満では閉じ、遷移中は表示し、遷移完了後に再び閉じることを確認する。
         */
        @Test
        void showsDialogOnlyAfterDelayAndClearsItAfterNavigation() {
                // 事前準備
                page.navigate(BrowserTestConfig.baseUrl() + "/area-sql");
                page.waitForLoadState(LoadState.LOAD);

                // 実行
                Locator dialog = page.locator("#navigation-loading-dialog");
                // 検証
                assertFalse(Boolean.TRUE.equals(dialog.evaluate("element => element.open")),
                                "Dialog must start closed");
                saveCapture("05-browser-normal.png");

                CDPSession cdp = context.newCDPSession(page);
                cdp.send("Network.enable");
                JsonObject networkConditions = new JsonObject();
                networkConditions.addProperty("offline", false);
                networkConditions.addProperty(
                                "latency", BrowserTestConfig.navigationDelayMillis());
                networkConditions.addProperty("downloadThroughput", 1_000_000.0);
                networkConditions.addProperty("uploadThroughput", 1_000_000.0);
                cdp.send("Network.emulateNetworkConditions", networkConditions);

                Locator homeLink = page.locator("a[href='/']").first();
                BoundingBox box = homeLink.boundingBox();
                // 検証
                assertTrue(box != null, "Home navigation link must be visible");
                moveMouseHumanLike(box.x + box.width / 2, box.y + box.height / 2);
                page.waitForTimeout(100);
                page.mouse().click(box.x + box.width / 2, box.y + box.height / 2);

                page.waitForTimeout(BrowserTestConfig.loadingDelayMillis() - 100);
                // 検証
                assertFalse(Boolean.TRUE.equals(dialog.evaluate("element => element.open")),
                                "Dialog must remain hidden before the 500ms threshold");
                page.waitForTimeout(180);
                // 検証
                assertTrue(Boolean.TRUE.equals(dialog.evaluate("element => element.open")),
                                "Dialog must open after the 500ms threshold while navigation is pending");
                saveCapture("06-browser-loading-dialog.png");

                page.waitForURL("**/", new com.microsoft.playwright.Page.WaitForURLOptions()
                                .setTimeout(BrowserTestConfig.timeoutMillis()));
                page.waitForLoadState(LoadState.LOAD);
                // 検証
                assertFalse(Boolean.TRUE.equals(page.locator("#navigation-loading-dialog").evaluate(
                                "element => element.open")),
                                "Dialog must be cleared after navigation completes");
                saveCapture("07-browser-after-navigation.png");
        }
}

