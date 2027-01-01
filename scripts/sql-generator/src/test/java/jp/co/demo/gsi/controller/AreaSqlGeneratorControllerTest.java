package jp.co.demo.gsi.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.io.IOException;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.gsi.service.AreaSqlGenerationService;
import jp.co.demo.gsi.service.GeneratedSql;

@WebMvcTest(AreaSqlGeneratorController.class)
class AreaSqlGeneratorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AreaSqlGenerationService generationService;

    @Test
    void showsTheSqlGenerationForm() throws Exception {
        // 事前準備
        // 実行
        mockMvc.perform(get("/"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("index"))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.containsString("面積データ SQL 生成")));
    }

    @Test
    void downloadsGeneratedSql() throws Exception {
        // 事前準備
        LocalDate surveyDate = LocalDate.of(2026, 7, 1);
        when(generationService.generate(surveyDate, "operator"))
                .thenReturn(new GeneratedSql(
                        "insert_tbl_area_20260701.sql",
                        "INSERT INTO tbl_area;\n",
                        1965,
                        "https://example.test/area.csv"));

        mockMvc.perform(post("/generate")
                        .param("surveyDate", "2026-07-01")
                        .param("userName", "operator"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                // 検証
                .andExpect(header().string(
                        "Content-Disposition",
                        org.hamcrest.Matchers.containsString("insert_tbl_area_20260701.sql")))
                // 検証
                .andExpect(header().string("X-Generated-Row-Count", "1965"))
                // 検証
                .andExpect(content().string("INSERT INTO tbl_area;\n"));

        
        // 検証
        verify(generationService).generate(surveyDate, "operator");
    }

    @Test
    void rejectsBlankUserNameWithoutCallingGenerator() throws Exception {
        // 事前準備
        // 実行
        mockMvc.perform(post("/generate")
                        .param("surveyDate", "2026-07-01")
                        .param("userName", " "))
                // 検証
                .andExpect(status().isBadRequest())
                // 検証
                .andExpect(view().name("index"))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("登録者名を入力してください")));
    }

    @Test
    void showsAnErrorWhenTheOfficialCsvCannotBeFetched() throws Exception {
        // 事前準備
        when(generationService.generate(LocalDate.of(2026, 7, 1), "master"))
                .thenThrow(new IOException("source unavailable"));

        // 実行
        mockMvc.perform(post("/generate")
                        .param("surveyDate", "2026-07-01")
                        .param("userName", "master"))
                // 検証
                .andExpect(status().isBadGateway())
                // 検証
                .andExpect(view().name("index"))
                // 検証
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("国土地理院のCSVを取得できませんでした")));
    }
}

