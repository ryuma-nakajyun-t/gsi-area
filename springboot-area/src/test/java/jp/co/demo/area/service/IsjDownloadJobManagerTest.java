package jp.co.demo.area.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 一括ダウンロードジョブの入力検証と進捗更新を確認する。
 */
class IsjDownloadJobManagerTest {
    private static final String ZIP_URL =
            "https://nlftp.mlit.go.jp/isj/dls/data/18.0b/01000-18.0b.zip";

    private final IsjService isjService = mock(IsjService.class);
    private final IsjDownloadJobManager manager =
            new IsjDownloadJobManager(isjService);

    /**
     * テスト終了後にバックグラウンド実行器を停止する。
     */
    @AfterEach
    void stopExecutor() {
        manager.stopExecutor();
    }

    /**
     * 1ジョブあたり20件を超えるURLを拒否する。
     */
    @Test
    void rejectsBatchLargerThanTwentyFiles() {
        List<String> urls = Collections.nCopies(
                IsjDownloadJobManager.MAX_FILES_PER_JOB + 1, ZIP_URL);

        assertThrows(IllegalArgumentException.class,
                () -> manager.start(urls, "令和7年", "gaiku", "13", ""));
    }

    /**
     * 公式ドメイン以外のZIP URLをジョブに登録しない。
     */
    @Test
    void rejectsExternalZipUrl() {
        assertThrows(IllegalArgumentException.class,
                () -> manager.start(
                        List.of("https://example.com/data.zip"),
                        "令和7年", "gaiku", "13", ""));
    }

    /**
     * 受信中の割合と完了状態を進捗照会へ反映する。
     *
     * @throws Exception 同期ラッチ待機が失敗した場合
     */
    @Test
    void reportsDownloadAndCompletionProgress() throws Exception {
        CountDownLatch progressReported = new CountDownLatch(1);
        CountDownLatch allowCompletion = new CountDownLatch(1);
        when(isjService.downloadAndImport(
                eq(ZIP_URL),
                eq("令和7年"),
                eq("gaiku"),
                eq("13"),
                eq(""),
                any(IsjService.DownloadProgressListener.class)))
                .thenAnswer(invocation -> {
                    IsjService.DownloadProgressListener listener = invocation.getArgument(5);
                    listener.update(50, 100, "downloading");
                    progressReported.countDown();
                    if (!allowCompletion.await(2, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Test did not release the job.");
                    }
                    listener.update(100, 100, "registering");
                    return new IsjService.DownloadResult(true, "01000-令和7年.zip", 10, null);
                });

        String id = manager.start(List.of(ZIP_URL), "令和7年", "gaiku", "13", "");
        try {
            assertTrue(progressReported.await(2, TimeUnit.SECONDS));
            IsjDownloadJobManager.JobStatus running = manager.status(id).orElseThrow();
            assertEquals("RUNNING", running.state());
            assertEquals(45, running.percentage());
            assertEquals("01000-18.0b.zip", running.currentFile());
        } finally {
            allowCompletion.countDown();
        }

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        IsjDownloadJobManager.JobStatus completed = manager.status(id).orElseThrow();
        while (!"COMPLETED".equals(completed.state()) && System.nanoTime() < deadline) {
            Thread.sleep(10);
            completed = manager.status(id).orElseThrow();
        }
        assertEquals("COMPLETED", completed.state());
        assertEquals(100, completed.percentage());
        assertEquals(1, completed.completedFiles());
    }
}
