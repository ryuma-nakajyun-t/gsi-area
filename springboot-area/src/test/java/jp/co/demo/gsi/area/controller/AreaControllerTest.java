package jp.co.demo.gsi.area.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.area.entity.Area;
import jp.co.demo.gsi.area.service.AreaService;

@WebMvcTest(
                controllers = AreaController.class)
@Import(SecurityConfig.class)
class AreaControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private AreaService areaService;

        /**
         * 動作を検証する。
         */
        @Test
        void displaysLatestAreasAndHandlesUnpublishedArea() throws Exception {
                // 事前準備
                when(areaService.findSurveyDates()).thenReturn(List.of(LocalDate.of(2026, 7, 1)));
                when(areaService.findPrefectureNames()).thenReturn(List.of("北海道"));
                when(areaService.findAreas(LocalDate.of(2026, 7, 1), null, null)).thenReturn(List.of(
                                /**
                                 * 指定処理を実行する。
                                 */
                                new Area(
                                                "01100",
                                                1,
                                                "北海道",
                                                "PREFECTURE",
                                                "北海道",
                                                /**
                                                 * 指定処理を実行する。
                                                 */
                                                new BigDecimal("83424.45"),
                                                null,
                                                LocalDate.of(2026, 7, 1),
                                                "面積調",
                                                "https://example.com/area",
                                                null),
                                /**
                                 * 指定処理を実行する。
                                 */
                                new Area(
                                                "99999",
                                                1,
                                                "北海道",
                                                "MUNICIPALITY",
                                                "面積未公表の自治体",
                                                null,
                                                null,
                                                LocalDate.of(2026, 7, 1),
                                                "面積調",
                                                "https://example.com/area",
                                                7)));

                // 実行
                mockMvc.perform(get("/areas"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("areas"))
                                // 検証
                                .andExpect(content().string(containsString(
                                                "href=\"/isj\"")))
                                // 検証
                                .andExpect(content().string(org.hamcrest.Matchers.not(
                                                containsString("target=\"_blank\""))))
                                // 検証
                                .andExpect(content().string(containsString("表示件数:")))
                                // 検証
                                .andExpect(content().string(containsString("北海道")))
                                // 検証
                                .andExpect(content().string(containsString("83424.45")))
                                // 検証
                                .andExpect(content().string(containsString("未公表")))
                                // 検証
                                .andExpect(content().string(containsString("reportRow=7")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void displaysEmptyStateWhenNoAreasExist() throws Exception {
                // 事前準備
                when(areaService.findSurveyDates()).thenReturn(List.of());
                when(areaService.findAreas(null, null, null)).thenReturn(List.of());

                // 実行
                mockMvc.perform(get("/areas"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("areas"))
                                // 検証
                                .andExpect(content().string(containsString("面積データがありません")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void displaysAreaDetailsForTheSelectedSurveyDate() throws Exception {
                // 事前準備
                LocalDate surveyDate = LocalDate.of(2026, 7, 1);
                when(areaService.findArea("01100", surveyDate, null)).thenReturn(Optional.of(
                                /**
                                 * 指定処理を実行する。
                                 */
                                new Area(
                                                "01100",
                                                1,
                                                "北海道",
                                                "PREFECTURE",
                                                "北海道",
                                                /**
                                                 * 指定処理を実行する。
                                                 */
                                                new BigDecimal("83424.45"),
                                                "一部境界未定",
                                                surveyDate,
                                                "面積調",
                                                "https://example.com/area",
                                                null)));

                mockMvc.perform(get("/areas/01100").param("surveyDate", surveyDate.toString()))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("area-detail"))
                                // 検証
                                .andExpect(content().string(containsString("標準地域コード")))
                                // 検証
                                .andExpect(content().string(containsString("83424.45 km²")))
                                // 検証
                                .andExpect(content().string(containsString("一部境界未定")));
        }

        /**
         * 検索条件に一致する内容を取得する。
         */
        @Test
        void findsHistoricalAreaByItsReportRowWhenCodesAreReused() throws Exception {
                // 事前準備
                LocalDate surveyDate = LocalDate.of(1989, 10, 1);
                when(areaService.findArea("24303", surveyDate, 303)).thenReturn(Optional.of(
                                /**
                                 * 指定処理を実行する。
                                 */
                                new Area(
                                                "24303",
                                                24,
                                                "三重県",
                                                "MUNICIPALITY",
                                                "木曽岬町",
                                                null,
                                                "境界未定",
                                                surveyDate,
                                                "面積調",
                                                "https://example.com/area",
                                                303)));

                mockMvc.perform(get("/areas/24303")
                                .param("surveyDate", surveyDate.toString())
                                .param("reportRow", "303"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(content().string(containsString("木曽岬町")));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void returnsNotFoundForAnUnknownArea() throws Exception {
                // 事前準備
                when(areaService.findArea("99999", LocalDate.of(2026, 7, 1), null))
                                .thenReturn(Optional.empty());

                // 実行
                mockMvc.perform(get("/areas/99999").param("surveyDate", "2026-07-01"))
                                // 検証
                                .andExpect(status().isNotFound());
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void allowsAnonymousVisitorsToViewAreas() throws Exception {
                // 事前準備
                when(areaService.findSurveyDates()).thenReturn(List.of());
                when(areaService.findAreas(null, null, null)).thenReturn(List.of());

                // 実行
                mockMvc.perform(get("/areas"))
                                // 検証
                                .andExpect(status().isOk())
                                // 検証
                                .andExpect(view().name("areas"));
        }

        /**
         * 指定処理を実行する。
         */
        @Test
        void doesNotExposeALoginPage() throws Exception {
                // 事前準備
                // 実行
                mockMvc.perform(get("/login"))
                                // 検証
                                .andExpect(status().isNotFound());
        }
}

