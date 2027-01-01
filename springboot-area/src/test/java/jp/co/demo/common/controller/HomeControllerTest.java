package jp.co.demo.common.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
class HomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 指定処理を実行する。
     */
    @Test
    void showsUnifiedHomeWithLinksToAllApplications() throws Exception {
        // 事前準備
        // 実行
        mockMvc.perform(get("/"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("home"))
                // 検証
                .andExpect(content().string(containsString("href=\"/pref\"")))
                // 検証
                .andExpect(content().string(containsString("href=\"/isj\"")))
                // 検証
                .andExpect(content().string(containsString("href=\"/areas\"")))
                // 検証
                .andExpect(content().string(containsString("href=\"/area-sql\"")))
                // 検証
                .andExpect(content().string(containsString("面積一覧")))
                // 検証
                .andExpect(content().string(containsString("面積SQL生成")))
                // 検証
                .andExpect(content().string(containsString("href=\"/weather/national\"")))
                // 検証
                .andExpect(content().string(containsString("気象データ取得")))
                // 検証
                .andExpect(content().string(containsString("取得データ一覧")))
                // 検証
                .andExpect(content().string(containsString("href=\"/operations/logs\"")))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("target=\"_blank\""))))
                // 検証
                .andExpect(content().string(containsString("gsi-nav-heading\">面積</span>")))
                // 検証
                .andExpect(content().string(containsString("gsi-nav-heading\">運用</span>")))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("東京の気象データ"))))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("全国の気象データ"))));
    }
}

