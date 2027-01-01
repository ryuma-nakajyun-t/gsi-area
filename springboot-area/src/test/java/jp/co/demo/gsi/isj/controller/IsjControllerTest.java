package jp.co.demo.gsi.isj.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jp.co.demo.common.config.SecurityConfig;
import jp.co.demo.gsi.isj.entity.IsjMunicipality;
import jp.co.demo.gsi.isj.service.IsjDownloadJobManager;
import jp.co.demo.gsi.isj.service.IsjOfficialDownloadCatalog;
import jp.co.demo.gsi.isj.service.IsjOfficialDownloadCatalog.GeneratedZip;
import jp.co.demo.gsi.isj.service.IsjService;

@WebMvcTest(controllers = IsjController.class)
@Import(SecurityConfig.class)
class IsjControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IsjService isjService;

    @MockitoBean
    private IsjOfficialDownloadCatalog downloadCatalog;

    @MockitoBean
    private IsjDownloadJobManager downloadJobManager;

    /**
     * 指定処理を実行する。
     */
    @Test
    void showsIsjPage() throws Exception {
        // 事前準備
        when(isjService.findAddresses(null, null, null)).thenReturn(List.of());
        when(isjService.findDownloads()).thenReturn(List.of());
        when(isjService.findPrefectureNames()).thenReturn(List.of("東京都"));
        when(isjService.findMunicipalities())
                .thenReturn(List.of(new IsjMunicipality("13101", "東京都", "千代田区")));
        when(isjService.findSurveyYears()).thenReturn(List.of("令和7年", "令和6年"));

        // 実行
        mockMvc.perform(get("/isj"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(view().name("isj"))
                // 検証
                .andExpect(content().string(containsString("<select id=\"prefecture\" name=\"prefecture\">")))
                // 検証
                .andExpect(content().string(containsString("<option value=\"東京都\">東京都</option>")))
                // 検証
                .andExpect(content().string(containsString("<select id=\"municipalityCode\" name=\"municipalityCode\">")))
                // 検証
                .andExpect(content().string(containsString("<option value=\"13101\">東京都 / 千代田区</option>")))
                // 検証
                .andExpect(content().string(containsString("href=\"#data-section\"")))
                // 検証
                .andExpect(content().string(containsString("href=\"#records-section\"")))
                // 検証
                .andExpect(content().string(containsString("DOWNLOAD / UPLOAD")))
                // 検証
                .andExpect(content().string(containsString("一覧表示")))
                // 検証
                .andExpect(content().string(containsString("id=\"urlSurveyYear\"")))
                // 検証
                .andExpect(content().string(containsString("id=\"sourceUrls\"")))
                // 検証
                .andExpect(content().string(containsString("id=\"generate-download-urls\"")))
                // 検証
                .andExpect(content().string(containsString("id=\"destinationSubdirectory\"")))
                // 検証
                .andExpect(content().string(containsString("id=\"download-progress\"")))
                // 検証
                .andExpect(content().string(containsString("id=\"uploadSurveyYear\"")))
                // 検証
                .andExpect(content().string(containsString("value=\"令和7年\"")))
                // 検証
                .andExpect(content().string(containsString("selected=\"selected\"")))
                // 検証
                .andExpect(content().string(containsString("class=\"required-indicator\">必須</span>")));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void filtersBySelectedMunicipality() throws Exception {
        // 事前準備
        when(isjService.findAddresses(null, null, "13101")).thenReturn(List.of());
        when(isjService.findDownloads()).thenReturn(List.of());
        when(isjService.findPrefectureNames()).thenReturn(List.of("東京都"));
        when(isjService.findMunicipalities())
                .thenReturn(List.of(new IsjMunicipality("13101", "東京都", "千代田区")));
        when(isjService.findSurveyYears()).thenReturn(List.of("令和7年"));

        // 実行
        mockMvc.perform(get("/isj").param("municipalityCode", "13101"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().string(containsString(
                        "selected=\"selected\">東京都 / 千代田区</option>")));

        
        // 検証
        verify(isjService).findAddresses(null, null, "13101");
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void startsUrlDownload() throws Exception {
        // 事前準備
        // 実行
        mockMvc.perform(post("/isj/download")
                        .with(csrf())
                        .param("sourceUrl",
                                "https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip")
                        .param("surveyYear", "令和7年")
                        .param("level", "gaiku")
                        .param("prefectureCode", "13"))
                // 検証
                .andExpect(status().is3xxRedirection())
                // 検証
                .andExpect(redirectedUrl("/isj"));

        
        // 検証
        verify(downloadJobManager).start(
                List.of("https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip"),
                "令和7年", "gaiku", "13", "");
    }

    /**
     * 結果を生成する。
     */
    @Test
    void generatesOfficialZipUrls() throws Exception {
        // 事前準備
        when(downloadCatalog.generateUrls("令和7年", "gaiku", "13"))
                .thenReturn(List.of(new GeneratedZip(
                        "01000-18.0b.zip",
                        "https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip")));

        // 実行
        mockMvc.perform(get("/isj/download-urls")
                        .param("surveyYear", "令和7年")
                        .param("level", "gaiku")
                        .param("prefectureCode", "13"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().string(containsString("01000-18.0b.zip")))
                // 検証
                .andExpect(content().string(containsString("/isj/dls/data/18.0b/01000-18.0b.zip")));
    }

    /**
     * 指定処理を実行する。
     */
    @Test
    void startsBatchDownloadJob() throws Exception {
        // 事前準備
        when(downloadJobManager.start(
                List.of("https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip"),
                "令和7年", "gaiku", "13", "令和7年"))
                .thenReturn("job-123");

        // 実行
        mockMvc.perform(post("/isj/download-jobs")
                        .with(csrf())
                        .contentType("application/json")
                        .content("""
                                {
                                  "sourceUrls": ["https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip"],
                                  "surveyYear": "令和7年",
                                  "level": "gaiku",
                                  "prefectureCode": "13",
                                  "destinationSubdirectory": "令和7年"
                                }
                                """))
                // 検証
                .andExpect(status().isAccepted())
                // 検証
                .andExpect(content().string(containsString("job-123")));
    }

    /**
     * 指定された内容を取得する。
     */
    @Test
    void getsDownloadJobProgress() throws Exception {
        // 事前準備
        when(downloadJobManager.status("job-123")).thenReturn(Optional.of(
                new IsjDownloadJobManager.JobStatus(
                        "job-123", "RUNNING", 35, 1, 2, "01000.zip",
                        "1/2件目を受信中", List.of())));

        // 実行
        mockMvc.perform(get("/isj/download-jobs/job-123"))
                // 検証
                .andExpect(status().isOk())
                // 検証
                .andExpect(content().string(containsString("\"percentage\":35")))
                // 検証
                .andExpect(content().string(containsString("\"completedFiles\":1")));
    }
}

