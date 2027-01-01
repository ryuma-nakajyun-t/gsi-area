package jp.co.demo.gsi.n03.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.n03.entity.N03FeatureCollection;
import jp.co.demo.gsi.n03.entity.N03Prefecture;
import jp.co.demo.gsi.n03.service.N03BoundaryService;

@WebMvcTest(controllers = N03MapController.class)
@Import(SecurityConfig.class)
class N03MapControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private N03BoundaryService n03BoundaryService;

        /**
         * 指定処理を実行する。
         */
        @Test
        void showsTheMapPageWithAvailablePrefectures() throws Exception {
                // 事前準備
                when(n03BoundaryService.findPrefectures())
                                .thenReturn(List.of(new N03Prefecture("01", "北海道")));

                // 実行
                mockMvc.perform(get("/map"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("n03-map"))
                                .andExpect(content().string(containsString("北海道")));
        }

        @Test
        void preselectsPrefecturePassedFromTheCoordinateList() throws Exception {
                when(n03BoundaryService.findPrefectures()).thenReturn(List.of(
                                new N03Prefecture("01", "北海道"),
                                new N03Prefecture("13", "東京都")));

                mockMvc.perform(get("/map").param("prefectureCode", "13"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString(
                                                "<option value=\"13\"")))
                                .andExpect(content().string(containsString(
                                                "selected=\"selected\">東京都")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void returnsGeoJsonForASelectedPrefecture() throws Exception {
                // 事前準備
                when(n03BoundaryService.findByPrefectureCode("01"))
                                .thenReturn(new N03FeatureCollection("FeatureCollection", List.of()));

                // 実行
                mockMvc.perform(get("/api/n03/01"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(content().contentTypeCompatibleWith(
                                                MediaType.parseMediaType("application/geo+json")))
                                // 検証
                                .andExpect(jsonPath("$.type").value("FeatureCollection"))
                                // 検証
                                .andExpect(jsonPath("$.features").isEmpty());
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void rejectsInvalidPrefectureCodes() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(get("/api/n03/1"))
                                // 検証
                                .andExpect(status().isBadRequest());
        }
}

