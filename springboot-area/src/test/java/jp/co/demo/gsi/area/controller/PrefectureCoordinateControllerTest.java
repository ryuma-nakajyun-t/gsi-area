package jp.co.demo.gsi.area.controller;

import static org.mockito.BDDMockito.given;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.area.model.PrefectureCoordinate;
import jp.co.demo.gsi.area.service.PrefectureCoordinateService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PrefectureCoordinateController.class)
@Import(SecurityConfig.class)
class PrefectureCoordinateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PrefectureCoordinateService prefectureCoordinateService;

    /**
     * 指定処理を実行する。
     */
    @Test
    void displaysCoordinatesAtCurrentAndLegacyPaths() throws Exception {
        // 事前準備
        given(prefectureCoordinateService.findAll()).willReturn(List.of(
                /**
                 * 指定処理を実行する。
                 */
                new PrefectureCoordinate(1, "北海道", "札幌市",
                        "43°03′52″", "141°20′49″", 43.064444, 141.346944)));

        // 実行
        mockMvc.perform(get("/pref"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("prefecture-coordinates"))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.containsString("北海道")))
                // 検証
                .andExpect(content().string(org.hamcrest.Matchers.containsString("札幌市")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/map?prefectureCode=01\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"region\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("北海道地方")))
                .andExpect(content().string(not(
                        org.hamcrest.Matchers.containsString("日付を選択"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "sort=PREFECTURE_CODE")));

        mockMvc.perform(get("/index"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("prefecture-coordinates"));
    }

    @Test
    void filtersCoordinatesByEightRegionClassification() throws Exception {
        given(prefectureCoordinateService.findAll()).willReturn(List.of(
                new PrefectureCoordinate(1, "北海道", "札幌市",
                        "43°03′52″", "141°20′49″", 43.064444, 141.346944),
                new PrefectureCoordinate(2, "青森県", "青森市",
                        "40°49′28″", "140°44′24″", 40.824444, 140.74),
                new PrefectureCoordinate(13, "東京都", "新宿区",
                        "35°41′22″", "139°41′30″", 35.689444, 139.691667)));

        mockMvc.perform(get("/pref").param("region", "TOHOKU"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("<td>青森県</td>")))
                .andExpect(content().string(not(
                        org.hamcrest.Matchers.containsString("<td>北海道</td>"))))
                .andExpect(content().string(not(
                        org.hamcrest.Matchers.containsString("<td>東京都</td>"))));
    }

    @Test
    void sortsCoordinatesByNumericLatitudeDescending() throws Exception {
        given(prefectureCoordinateService.findAll()).willReturn(List.of(
                new PrefectureCoordinate(2, "青森県", "青森市",
                        "40°49′28″", "140°44′24″", 40.824444, 140.74),
                new PrefectureCoordinate(13, "東京都", "新宿区",
                        "35°41′22″", "139°41′30″", 35.689444, 139.691667),
                new PrefectureCoordinate(1, "北海道", "札幌市",
                        "43°03′52″", "141°20′49″", 43.064444, 141.346944)));

        String content = mockMvc.perform(get("/pref")
                        .param("sort", "LATITUDE")
                        .param("direction", "DESC"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.junit.jupiter.api.Assertions.assertTrue(
                content.indexOf("<td>43°03′52″</td>") < content.indexOf("<td>40°49′28″</td>"));
        org.junit.jupiter.api.Assertions.assertTrue(
                content.indexOf("<td>40°49′28″</td>") < content.indexOf("<td>35°41′22″</td>"));
    }
}

