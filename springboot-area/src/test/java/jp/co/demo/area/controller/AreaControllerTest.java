package jp.co.demo.area.controller;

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

import jp.co.demo.area.config.SecurityConfig;
import jp.co.demo.area.entity.Area;
import jp.co.demo.area.service.AreaService;

@WebMvcTest(
                controllers = AreaController.class)
@Import(SecurityConfig.class)
class AreaControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private AreaService areaService;

        @Test
        void displaysLatestAreasAndHandlesUnpublishedArea() throws Exception {
                when(areaService.findSurveyDates()).thenReturn(List.of(LocalDate.of(2026, 7, 1)));
                when(areaService.findPrefectureNames()).thenReturn(List.of("北海道"));
                when(areaService.findAreas(LocalDate.of(2026, 7, 1), null, null)).thenReturn(List.of(
                                new Area(
                                                "01100",
                                                1,
                                                "北海道",
                                                "PREFECTURE",
                                                "北海道",
                                                new BigDecimal("83424.45"),
                                                null,
                                                LocalDate.of(2026, 7, 1),
                                                "面積調",
                                                "https://example.com/area",
                                                null),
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

                mockMvc.perform(get("/areas"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("areas"))
                                .andExpect(content().string(containsString(
                                                "href=\"/isj\"")))
                                .andExpect(content().string(org.hamcrest.Matchers.not(
                                                containsString("target=\"_blank\""))))
                                .andExpect(content().string(containsString("表示件数:")))
                                .andExpect(content().string(containsString("北海道")))
                                .andExpect(content().string(containsString("83424.45")))
                                .andExpect(content().string(containsString("未公表")))
                                .andExpect(content().string(containsString("reportRow=7")));
        }

        @Test
        void displaysEmptyStateWhenNoAreasExist() throws Exception {
                when(areaService.findSurveyDates()).thenReturn(List.of());
                when(areaService.findAreas(null, null, null)).thenReturn(List.of());

                mockMvc.perform(get("/areas"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("areas"))
                                .andExpect(content().string(containsString("面積データがありません")));
        }

        @Test
        void displaysAreaDetailsForTheSelectedSurveyDate() throws Exception {
                LocalDate surveyDate = LocalDate.of(2026, 7, 1);
                when(areaService.findArea("01100", surveyDate, null)).thenReturn(Optional.of(
                                new Area(
                                                "01100",
                                                1,
                                                "北海道",
                                                "PREFECTURE",
                                                "北海道",
                                                new BigDecimal("83424.45"),
                                                "一部境界未定",
                                                surveyDate,
                                                "面積調",
                                                "https://example.com/area",
                                                null)));

                mockMvc.perform(get("/areas/01100").param("surveyDate", surveyDate.toString()))
                                .andExpect(status().isOk())
                                .andExpect(view().name("area-detail"))
                                .andExpect(content().string(containsString("標準地域コード")))
                                .andExpect(content().string(containsString("83424.45 km²")))
                                .andExpect(content().string(containsString("一部境界未定")));
        }

        @Test
        void findsHistoricalAreaByItsReportRowWhenCodesAreReused() throws Exception {
                LocalDate surveyDate = LocalDate.of(1989, 10, 1);
                when(areaService.findArea("24303", surveyDate, 303)).thenReturn(Optional.of(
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
                                .andExpect(status().isOk())
                                .andExpect(content().string(containsString("木曽岬町")));
        }

        @Test
        void returnsNotFoundForAnUnknownArea() throws Exception {
                when(areaService.findArea("99999", LocalDate.of(2026, 7, 1), null))
                                .thenReturn(Optional.empty());

                mockMvc.perform(get("/areas/99999").param("surveyDate", "2026-07-01"))
                                .andExpect(status().isNotFound());
        }

        @Test
        void allowsAnonymousVisitorsToViewAreas() throws Exception {
                when(areaService.findSurveyDates()).thenReturn(List.of());
                when(areaService.findAreas(null, null, null)).thenReturn(List.of());

                mockMvc.perform(get("/areas"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("areas"));
        }

        @Test
        void doesNotExposeALoginPage() throws Exception {
                mockMvc.perform(get("/login"))
                                .andExpect(status().isNotFound());
        }
}
