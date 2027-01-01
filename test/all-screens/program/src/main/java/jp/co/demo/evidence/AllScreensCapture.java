package jp.co.demo.evidence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Response;

/**
 * GSI業務画面を全ページキャプチャし、Excel証跡へ埋め込む。
 */
public class AllScreensCapture {
        private static final String BASE_URL = "http://localhost:8080";
        private static final Path PROJECT_ROOT = Paths.get(
                        "C:/git/gsi-area/test/all-screens");
        private static final String EDGE = "C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe";
        private static final DateTimeFormatter CAPTURE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

        /**
         * 全画面を撮影し、一覧と画像シートを持つExcelブックへ保存する。
         */
        public static void main(String[] args) throws Exception {
                Path captures = PROJECT_ROOT.resolve("captures");
                Path results = PROJECT_ROOT.resolve("results");
                Files.createDirectories(captures);
                Files.createDirectories(results);

                List<CaptureResult> capturesResults = new ArrayList<>();
                try (Playwright playwright = Playwright.create()) {
                        Browser browser = playwright.chromium().launch(
                                        new BrowserType.LaunchOptions()
                                                        .setExecutablePath(Paths.get(EDGE))
                                                        .setHeadless(false));
                        try (BrowserContextSupport contextSupport = new BrowserContextSupport(browser)) {
                                Page page = contextSupport.page();

                                for (ScreenRoute screen : screenRoutes()) {
                                        Response response = page.navigate(BASE_URL + screen.route());
                                        page.waitForTimeout(700);

                                        int status = response == null ? 0 : response.status();
                                        String timestamp = LocalDateTime.now().format(CAPTURE_TIMESTAMP);
                                        String originalName = screen.fileName();
                                        int extensionIndex = originalName.lastIndexOf('.');
                                        String timestampedName = originalName.substring(0, extensionIndex)
                                                        + "-" + timestamp
                                                        + originalName.substring(extensionIndex);
                                        Path image = captures.resolve(timestampedName);
                                        page.screenshot(new Page.ScreenshotOptions()
                                                        .setPath(image)
                                                        .setFullPage(true));
                                        capturesResults.add(new CaptureResult(
                                                        screen.sheetName(),
                                                        screen.route(),
                                                        status,
                                                        image));
                                }
                        } finally {
                                browser.close();
                        }
                }

                Path workbook = results.resolve(
                                "all-screens-" + LocalDate.now() + ".xlsx");
                new AllScreensWorkbookWriter().write(capturesResults, workbook);
                System.out.println(workbook);
        }

        /**
         * Excelへ記録する画面一覧を返す。
         */
        private static List<ScreenRoute> screenRoutes() {
                return List.of(
                                new ScreenRoute("01 ホーム", "01_home.png", "/"),
                                new ScreenRoute("02 都道府県座標", "02_prefecture_coordinates.png", "/pref"),
                                new ScreenRoute("03 位置参照", "03_position_reference.png", "/isj"),
                                new ScreenRoute("04 行政区域図", "04_administrative_map.png", "/map"),
                                new ScreenRoute("05 面積一覧", "05_area_list.png", "/areas"),
                                new ScreenRoute("06 面積詳細", "06_area_detail.png",
                                                "/areas/13101?surveyDate=2026-07-01"),
                                new ScreenRoute("07 面積SQL", "07_area_sql.png", "/area-sql"),
                                new ScreenRoute("08 気象取得", "08_weather_national.png", "/weather/national"),
                                new ScreenRoute("09 気象一覧", "09_weather_downloads.png", "/weather/downloads"),
                                new ScreenRoute("10 気象運用", "10_weather_operations.png", "/weather/operations"),
                                new ScreenRoute("11 操作ログ", "11_operation_logs.png", "/operations/logs"),
                                new ScreenRoute("12 気象画面", "12_weather.png", "/weather"));
        }

        record ScreenRoute(String sheetName, String fileName, String route) {
        }

        record CaptureResult(
                        String sheetName,
                        String route,
                        int status,
                        Path image) {
        }

        /**
         * ブラウザーコンテキストとページを一式で管理する。
         */
        private static final class BrowserContextSupport implements AutoCloseable {
                private final com.microsoft.playwright.BrowserContext context;
                private final Page page;

                BrowserContextSupport(Browser browser) {
                        context = browser.newContext(
                                        new Browser.NewContextOptions().setViewportSize(2160, 1350));
                        page = context.newPage();
                }

                Page page() {
                        return page;
                }

                @Override
                public void close() {
                        context.close();
                }
        }
}
