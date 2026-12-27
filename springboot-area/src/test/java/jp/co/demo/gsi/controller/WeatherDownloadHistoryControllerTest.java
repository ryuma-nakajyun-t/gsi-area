package jp.co.demo.gsi.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jp.co.demo.gsi.model.WeatherDownloadRecord;
import jp.co.demo.gsi.service.WeatherCsvRepository;
import jp.co.demo.gsi.service.WeatherDownload;
import jp.co.demo.area.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Import(SecurityConfig.class)
@WebMvcTest(WeatherDownloadHistoryController.class)
class WeatherDownloadHistoryControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private WeatherCsvRepository csvRepository;

        @Test
        void showsSavedDownloadsAndLinksToTheirDetails() throws Exception {
                when(csvRepository.findAll()).thenReturn(List.of(sampleRecord()));

                mockMvc.perform(get("/weather/downloads"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("weather-downloads"))
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("東京")))
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("日平均気温")))
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("/weather/downloads/detail?")));
        }

        @Test
        void showsDownloadDetailsAndOffersTheSavedFile() throws Exception {
                when(csvRepository.findByKey(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.of(sampleRecord()));

                mockMvc.perform(get("/weather/downloads/detail")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("weather-download-detail"))
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("東京（s47662）")))
                                .andExpect(content().string(
                                                org.hamcrest.Matchers
                                                                .containsString("tokyo_weather_20250101_20250102.csv")))
                                .andExpect(content().string(
                                                org.hamcrest.Matchers.containsString("/weather/downloads/file?")));
        }

        @Test
        void returnsNotFoundForAnUnknownDownload() throws Exception {
                when(csvRepository.findByKey(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.empty());

                mockMvc.perform(get("/weather/downloads/detail")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                .andExpect(status().isNotFound())
                                .andExpect(view().name("weather-download-detail"))
                                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                                                "指定された登録データが見つかりません")));
        }

        @Test
        void downloadsTheStoredFile() throws Exception {
                byte[] csv = "date,temp\n2025-01-01,10.0".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                when(csvRepository.findFile(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201"))
                                .thenReturn(Optional.of(new WeatherDownload(
                                                "tokyo_weather_20250101_20250102.csv",
                                                "text/csv",
                                                csv,
                                                0)));

                mockMvc.perform(get("/weather/downloads/file")
                                .param("stationCode", "s47662")
                                .param("startDate", "2025-01-01")
                                .param("endDate", "2025-01-02")
                                .param("elementCodes", "101,201"))
                                .andExpect(status().isOk())
                                .andExpect(content().contentType(MediaType.parseMediaType("text/csv")))
                                .andExpect(header().string(
                                                "Content-Disposition",
                                                org.hamcrest.Matchers
                                                                .containsString("tokyo_weather_20250101_20250102.csv")))
                                .andExpect(content().bytes(csv));

                verify(csvRepository).findFile(
                                "s47662",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201");
        }

        @Test
        void explainsWhenDatabaseConfigurationIsMissing() throws Exception {
                when(csvRepository.findAll())
                                .thenThrow(new IllegalStateException("WEATHER_DB_URL と WEATHER_DB_USERNAME を設定してください"));

                mockMvc.perform(get("/weather/downloads"))
                                .andExpect(status().isServiceUnavailable())
                                .andExpect(view().name("weather-downloads"))
                                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                                                "WEATHER_DB_URL と WEATHER_DB_USERNAME")));
        }

        private WeatherDownloadRecord sampleRecord() {
                return new WeatherDownloadRecord(
                                "s47662",
                                "東京",
                                "44",
                                LocalDate.of(2025, 1, 1),
                                LocalDate.of(2025, 1, 2),
                                "101,201",
                                "tokyo_weather_20250101_20250102.csv",
                                "text/csv",
                                LocalDateTime.of(2025, 1, 3, 10, 30),
                                2048);
        }
}
