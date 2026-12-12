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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.area.entity.Area;
import jp.co.demo.area.service.AreaService;

@WebMvcTest(AreaController.class)
class AreaControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private AreaService areaService;

        @Test
        void displaysLatestAreasAndHandlesUnpublishedArea() throws Exception {
                when(areaService.findLatestSurvey()).thenReturn(List.of(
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
                                                "https://example.com/area"),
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
                                                "https://example.com/area")));

                mockMvc.perform(get("/areas"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("areas"))
                                .andExpect(content().string(containsString("最新調査日の登録件数:")))
                                .andExpect(content().string(containsString("北海道")))
                                .andExpect(content().string(containsString("83424.45")))
                                .andExpect(content().string(containsString("未公表")));
        }

        @Test
        void displaysEmptyStateWhenNoAreasExist() throws Exception {
                when(areaService.findLatestSurvey()).thenReturn(List.of());

                mockMvc.perform(get("/"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("areas"))
                                .andExpect(content().string(containsString("面積データがありません")));
        }
}
