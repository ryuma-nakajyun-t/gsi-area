package jp.co.demo.gsi.weather.controller;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.weather.service.WeatherDataDownloadService;
import jp.co.demo.gsi.weather.service.WeatherCsvRepository;
import jp.co.demo.gsi.weather.service.WeatherDownload;
import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import jp.co.demo.gsi.weather.model.WeatherStation;

@Import(SecurityConfig.class)
@WebMvcTest(WeatherDataController.class)
class WeatherDataControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private WeatherDataDownloadService downloadService;

        @MockitoBean
        private WeatherCsvRepository csvRepository;

        /**
         * 指定処理を実行する。
         */
        @Test
        void redirectsTheLegacyWeatherUrlToTheUnifiedWeatherPage() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(get("/weather"))
                                // 検証
                                .andExpect(status().is3xxRedirection())
                                // 検証
                                .andExpect(redirectedUrl("/weather/national"));
        }

        /**
         * 対象データをダウンロードする。
         */
        @Test
        void downloadsTheGeneratedArchive() throws Exception {
                // 事前準備
                byte[] zip = new byte[] { 'P', 'K', 3, 4 };
                WeatherDownloadForm form = new WeatherDownloadForm();
                form.setStartDate(LocalDate.of(1875, 6, 1));
                form.setEndDate(LocalDate.of(2026, 12, 11));
                when(downloadService.download(org.mockito.ArgumentMatchers.any()))
                                .thenReturn(new WeatherDownload(
                                                "tokyo_weather_18750601_20261211.zip",
                                                "application/zip",
                                                zip,
                                                4));

                mockMvc.perform(post("/weather/download").with(csrf())
                                .param("startDate", "1875-06-01")
                                .param("endDate", "2026-12-11")
                                .param("elementCodes", "201", "202", "203", "101", "401", "301", "302", "304", "305"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(content().contentType(MediaType.parseMediaType("application/zip")))
                                // 検証
                                .andExpect(header().string(
                                                "Content-Disposition",
                                                org.hamcrest.Matchers
                                                                .containsString("tokyo_weather_18750601_20261211.zip")))
                                // 検証
                                .andExpect(header().string("X-JMA-Request-Count", "4"))
                                // 検証
                                .andExpect(content().bytes(zip));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void rejectsInvalidDateRangesBeforeDownloading() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(post("/weather/download").with(csrf())
                                .param("startDate", "2026-12-11")
                                .param("endDate", "2026-12-10")
                                .param("elementCodes", "201"))
                                // 検証
                                .andExpect(status().isBadRequest())
                                // 検証
                                .andExpect(view().name("weather"))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("開始日は終了日以前にしてください")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void registersTheTokyoDownloadInMySql() throws Exception {
                // 事前準備
                when(downloadService.download(org.mockito.ArgumentMatchers.any()))
                                .thenReturn(new WeatherDownload(
                                                "tokyo_weather_20250101_20250102.csv",
                                                "text/csv",
                                                "csv".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                                1));

                // 実行
                mockMvc.perform(post("/weather/import").with(csrf())
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "201", "101"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("weather"))
                                // 検証
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("DBへ登録しました")));

                // 検証
                verify(csvRepository).upsert(
                                org.mockito.ArgumentMatchers.eq(new WeatherStation("s47662", "東京", "44")),
                                org.mockito.ArgumentMatchers.eq(LocalDate.of(2025, 1, 1)),
                                org.mockito.ArgumentMatchers.eq(LocalDate.of(2025, 1, 2)),
                                org.mockito.ArgumentMatchers.eq(java.util.List.of("201", "101")),
                                org.mockito.ArgumentMatchers.any(WeatherDownload.class));
        }
}

