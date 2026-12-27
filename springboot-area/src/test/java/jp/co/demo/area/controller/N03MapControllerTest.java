package jp.co.demo.area.controller;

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

import jp.co.demo.area.config.SecurityConfig;
import jp.co.demo.area.entity.N03FeatureCollection;
import jp.co.demo.area.entity.N03Prefecture;
import jp.co.demo.area.service.N03BoundaryService;

@WebMvcTest(controllers = N03MapController.class)
@Import(SecurityConfig.class)
class N03MapControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private N03BoundaryService n03BoundaryService;

        @Test
        void showsTheMapPageWithAvailablePrefectures() throws Exception {
                when(n03BoundaryService.findPrefectures())
                                .thenReturn(List.of(new N03Prefecture("01", "北海道")));

                mockMvc.perform(get("/map"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("n03-map"))
                                .andExpect(content().string(containsString("北海道")));
        }

        @Test
        void returnsGeoJsonForASelectedPrefecture() throws Exception {
                when(n03BoundaryService.findByPrefectureCode("01"))
                                .thenReturn(new N03FeatureCollection("FeatureCollection", List.of()));

                mockMvc.perform(get("/api/n03/01"))
                                .andExpect(status().isOk())
                                .andExpect(content().contentTypeCompatibleWith(
                                                MediaType.parseMediaType("application/geo+json")))
                                .andExpect(jsonPath("$.type").value("FeatureCollection"))
                                .andExpect(jsonPath("$.features").isEmpty());
        }

        @Test
        void rejectsInvalidPrefectureCodes() throws Exception {
                mockMvc.perform(get("/api/n03/1"))
                                .andExpect(status().isBadRequest());
        }
}
