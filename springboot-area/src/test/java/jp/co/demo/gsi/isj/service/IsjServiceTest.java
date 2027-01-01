package jp.co.demo.gsi.isj.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 位置参照情報サービスのURL、保存先、整備年度を検証する。
 */
class IsjServiceTest {

    /**
     * 公式サイトのHTTPS ZIP直リンクを受け付ける。
     */
    @Test
    void acceptsOfficialZipDirectLink() {
        // 事前準備
        // 実行
        var uri = IsjService.validateOfficialZipUrl(
                "https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip");

        
        // 検証
        assertEquals("nlftp.mlit.go.jp", uri.getHost());
    }

    /**
     * 公式ホスト以外やZIP以外のURLは拒否する。
     */
    @Test
    void rejectsNonOfficialZipUrl() {
        // 事前準備
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> IsjService.validateOfficialZipUrl(
                        "https://example.com/isj/dls/data/file.zip"));
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> IsjService.validateOfficialZipUrl(
                        "http://nlftp.mlit.go.jp/isj/dls/data/file.zip"));
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> IsjService.validateOfficialZipUrl(
                        "https://nlftp.mlit.go.jp/isj/dls/data/file.csv"));
    }

    /**
     * 指定保存先がdata/isjの外へ出る場合は拒否する。
     */
    @Test
    void rejectsArchiveDirectoryOutsideRoot() {
        // 事前準備
        IsjService service = new IsjService(mock(JdbcTemplate.class));

        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> service.validateArchiveSubdirectory("..\\outside"));
        // 検証
        assertThrows(IllegalArgumentException.class,
                () -> service.validateArchiveSubdirectory("C:\\outside"));
    }

    /**
     * 全公式年度を維持しつつ、DBにだけある既存年度も選択可能にする。
     */
    @Test
    void listsAllOfficialAndExistingSurveyYears() {
        // 事前準備
        // 実行
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForList(anyString(), eq(String.class)))
                .thenReturn(List.of("平成元年", "令和6年"));
        IsjService service = new IsjService(jdbcTemplate);

        List<String> years = service.findSurveyYears();

        // 検証
        assertTrue(years.containsAll(IsjOfficialDownloadCatalog.SURVEY_YEARS));
        // 検証
        assertTrue(years.contains("平成元年"));
        // 検証
        assertEquals("令和7年", years.get(0));
    }
}

