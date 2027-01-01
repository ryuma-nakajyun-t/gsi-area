package jp.co.demo.gsi.operations.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;
import java.util.List;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.operations.service.OperationLogService;
import jp.co.demo.gsi.operations.service.OperationLogService.OperationLogEntry;
import jp.co.demo.gsi.operations.service.OperationLogService.OperationLogPage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 操作ログ画面の表示と検索条件の受け渡しを検証する。
 */
@WebMvcTest(OperationLogController.class)
@Import(SecurityConfig.class)
class OperationLogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OperationLogService operationLogService;

    /**
     * 位置参照情報と気象データを同じ操作ログ一覧に表示する。
     *
     * @throws Exception 画面表示に失敗した場合
     */
    @Test
    void showsCombinedOperationLogPage() throws Exception {
        // 事前準備
        when(operationLogService.findPage("all", "all", 1)).thenReturn(
                new OperationLogPage(
                        List.of(new OperationLogEntry(
                                LocalDateTime.of(2026, 12, 28, 10, 0),
                                "isj",
                                "位置参照情報",
                                "ZIP取得・登録",
                                "failure",
                                "失敗",
                                "令和7年 / 街区 / 都道府県コード 13",
                                "test.zip",
                                "通信エラー")),
                                1, 25, 1, 1, "all", "all", List.of()));

        // 実行
        mockMvc.perform(get("/operations/logs"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("operation-logs"))
                // 検証
                .andExpect(content().string(containsString("操作ログ")))
                // 検証
                .andExpect(content().string(containsString("位置参照情報")))
                // 検証
                .andExpect(content().string(containsString("通信エラー")))
                // 検証
                .andExpect(content().string(containsString("/operations/logs")))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("target=\"_blank\""))));

        // 検証
        verify(operationLogService).findPage("all", "all", 1);
    }

    /**
     * 参照元、状態、ページ番号の検索条件をサービスへ渡す。
     *
     * @throws Exception 画面表示に失敗した場合
     */
    @Test
    void appliesLogFilters() throws Exception {
        // 事前準備
        when(operationLogService.findPage("weather", "success", 2)).thenReturn(
                new OperationLogPage(
                        List.of(new OperationLogEntry(
                                LocalDateTime.of(2026, 12, 27, 9, 0),
                                "weather",
                                "気象データ",
                                "データ登録",
                                "success",
                                "登録済み",
                                "東京 (s47662)",
                                "weather.csv",
                                "")),
                                2, 25, 30, 2, "weather", "success", List.of()));

        // 実行
        mockMvc.perform(get("/operations/logs")
                        .param("system", "weather")
                        .param("status", "success")
                        .param("page", "2"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().string(containsString("気象データ")))
                // 検証
                .andExpect(content().string(containsString("weather.csv")));

        // 検証
        verify(operationLogService).findPage("weather", "success", 2);
    }
}

