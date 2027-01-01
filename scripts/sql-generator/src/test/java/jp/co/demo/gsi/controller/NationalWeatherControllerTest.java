package jp.co.demo.gsi.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import jp.co.demo.gsi.model.WeatherRegion;
import jp.co.demo.gsi.model.WeatherStation;
import jp.co.demo.gsi.service.NationalWeatherService;
import jp.co.demo.gsi.service.WeatherDownload;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(NationalWeatherController.class)
class NationalWeatherControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NationalWeatherService nationalWeatherService;

    @Test
    void showsTheNationalStationForm() throws Exception {
        // 事前準備
        when(nationalWeatherService.findRegions())
                .thenReturn(List.of(new WeatherRegion("44", "東京")));

        // 実行
        mockMvc.perform(get("/weather/national"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("national-weather"))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("全国の過去の気象データ")))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("MySQLに登録")));
    }

    @Test
    void returnsStationOptionsAsJson() throws Exception {
        // 事前準備
        when(nationalWeatherService.findStations("11"))
                .thenReturn(List.of(new WeatherStation("s47401", "稚内", "11")));

        // 実行
        mockMvc.perform(get("/weather/national/regions/11/stations"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                // 検証
                .andExpect(jsonPath("$[0].id").value("s47401"))
                // 検証
                .andExpect(jsonPath("$[0].name").value("稚内"));
    }

    @Test
    void importsSelectedStationDataAndReportsSuccess() throws Exception {
        // 事前準備
        when(nationalWeatherService.findRegions())
                .thenReturn(List.of(new WeatherRegion("11", "宗谷")));
        when(nationalWeatherService.importToDatabase(any(), eq("11"), eq("a0024")))
                .thenReturn(new WeatherDownload(
                        "jma_weather_a0024_20250101_20250102.csv",
                        "text/csv",
                        "csv".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        1));

        // 実行
        mockMvc.perform(post("/weather/national/import")
                        .param("regionId", "11")
                        .param("stationId", "a0024")
                        .param("startDate", "2025-01-01")
                        .param("endDate", "2025-01-02")
                        .param("elementCodes", "201", "101"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("national-weather"))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DBへ登録しました")))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("jma_weather_a0024_20250101_20250102.csv")));
    }

    @Test
    void downloadsCsvForTheSelectedStation() throws Exception {
        // 事前準備
        when(nationalWeatherService.download(any(), eq("11"), eq("a0024")))
                .thenReturn(new WeatherDownload(
                        "jma_weather_a0024_20250101_20250102.csv",
                        "text/csv",
                        "csv".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        1));

        // 実行
        mockMvc.perform(post("/weather/national/download")
                        .param("regionId", "11")
                        .param("stationId", "a0024")
                        .param("startDate", "2025-01-01")
                        .param("endDate", "2025-01-02")
                        .param("elementCodes", "201"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(header().string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("jma_weather_a0024_20250101_20250102.csv")))
                // 検証
                .andExpect(content().bytes("csv".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}

