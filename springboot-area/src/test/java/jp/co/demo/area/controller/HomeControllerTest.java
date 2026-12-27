package jp.co.demo.area.controller;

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

import jp.co.demo.area.config.SecurityConfig;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
class HomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void showsUnifiedHomeWithLinksToAllApplications() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("home"))
                .andExpect(content().string(containsString("href=\"/isj\"")))
                .andExpect(content().string(containsString("href=\"/areas\"")))
                .andExpect(content().string(containsString("href=\"/area-sql\"")))
                .andExpect(content().string(containsString("面積一覧")))
                .andExpect(content().string(containsString("面積SQL生成")))
                .andExpect(content().string(containsString("href=\"/weather/national\"")))
                .andExpect(content().string(containsString("気象データ取得")))
                .andExpect(content().string(containsString("取得データ一覧")))
                .andExpect(content().string(containsString("href=\"/operations/logs\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("target=\"_blank\""))))
                .andExpect(content().string(containsString("gsi-nav-heading\">面積</span>")))
                .andExpect(content().string(containsString("gsi-nav-heading\">運用</span>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("東京の気象データ"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        containsString("全国の気象データ"))));
    }
}
