package jp.co.demo.gsi.area.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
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
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.area.service.AreaSqlGenerationService;
import jp.co.demo.gsi.area.model.GeneratedSql;
import jp.co.demo.gsi.operations.service.OperationLogRecorder;

@Import({SecurityConfig.class, OperationLogRecorder.class})
@WebMvcTest(AreaSqlGeneratorController.class)
class AreaSqlGeneratorControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private AreaSqlGenerationService generationService;

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsTheSqlGenerationForm() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(get("/area-sql"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("index"))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.containsString("面積データ SQL 生成")));
        }

        /**
         * 対象データをダウンロードする。
         */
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

                mockMvc.perform(post("/generate").with(csrf())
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

        /**
         * 指定処理を実行する。
         */
        @Test
        void rejectsBlankUserNameWithoutCallingGenerator() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(post("/generate").with(csrf())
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

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsAnErrorWhenTheOfficialCsvCannotBeFetched() throws Exception {
                // 事前準備
                when(generationService.generate(LocalDate.of(2026, 7, 1), "master"))
                                .thenThrow(new IOException("source unavailable"));

                // 実行
                mockMvc.perform(post("/generate").with(csrf())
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

