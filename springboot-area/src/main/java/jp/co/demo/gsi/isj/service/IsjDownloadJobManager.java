package jp.co.demo.gsi.isj.service;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;

/**
 * 位置参照情報の複数ZIP取得をバックグラウンドで実行し、進捗を提供する。
 */
@Service
public class IsjDownloadJobManager {
    /** 1回の一括取得で処理できるZIP数の上限。 */
    public static final int MAX_FILES_PER_JOB = 20;

    private final IsjService isjService;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "isj-download-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final ConcurrentHashMap<String, DownloadJob> jobs = new ConcurrentHashMap<>();

    /**
     * ダウンロード処理を実行するサービスを受け取る。
     *
     * @param isjService ZIP取得とデータ登録を担当するサービス
     */
    public IsjDownloadJobManager(IsjService isjService) {
        this.isjService = isjService;
    }

    /**
     * 入力を検証し、複数ZIPの非同期取得を開始する。
     *
     * @param sourceUrls 公式サイトのZIP直リンク
     * @param surveyYear ZIPに付与する整備年度
     * @param level データレベル
     * @param prefectureCode 任意の都道府県コード
     * @param destinationSubdirectory data/isj配下の保存先
     * @return 進捗照会に使うジョブID
     */
    public String start(
            List<String> sourceUrls,
            String surveyYear,
            String level,
            String prefectureCode,
            String destinationSubdirectory) {
        List<String> validatedUrls = validateRequest(
                sourceUrls, surveyYear, level, prefectureCode);
        isjService.validateArchiveSubdirectory(destinationSubdirectory);

        purgeExpiredJobs();
        String id = UUID.randomUUID().toString();
        DownloadJob job = new DownloadJob(id, validatedUrls.size());
        jobs.put(id, job);
        executor.execute(() -> run(job, validatedUrls, surveyYear, level,
                prefectureCode, destinationSubdirectory));
        return id;
    }

    /**
     * 指定ジョブの現在の状態を返す。
     *
     * @param id 進捗照会するジョブID
     * @return ジョブが存在する場合は進捗スナップショット
     */
    public Optional<JobStatus> status(String id) {
        DownloadJob job = jobs.get(id);
        return job == null ? Optional.empty() : Optional.of(job.snapshot());
    }

    /**
     * アプリケーション終了時に、バックグラウンド実行器を停止する。
     */
    @PreDestroy
    void stopExecutor() {
        executor.shutdownNow();
    }

    /**
     * URL、年度、レベル、都道府県の値を検証する。
     *
     * @param sourceUrls 複数のZIP直リンク
     * @param surveyYear 整備年度
     * @param level データレベル
     * @param prefectureCode 都道府県コード
     * @return 前後空白を除いた検証済みURL
     */
    private static List<String> validateRequest(
            List<String> sourceUrls,
            String surveyYear,
            String level,
            String prefectureCode) {
        if (sourceUrls == null || sourceUrls.isEmpty()
                || sourceUrls.size() > MAX_FILES_PER_JOB) {
            throw new IllegalArgumentException(
                    "ZIP URLは1～" + MAX_FILES_PER_JOB + "件で指定してください。");
        }
        if (!IsjOfficialDownloadCatalog.SURVEY_YEARS.contains(surveyYear)) {
            throw new IllegalArgumentException("整備年度を選択してください。");
        }
        if (!"gaiku".equals(level) && !"choaza".equals(level)) {
            throw new IllegalArgumentException("データレベルを選択してください。");
        }
        if (prefectureCode != null && !prefectureCode.isBlank()
                && !prefectureCode.matches("0[1-9]|[1-3][0-9]|4[0-7]")) {
            throw new IllegalArgumentException("都道府県コードは01～47で指定してください。");
        }

        List<String> validated = new ArrayList<>();
        for (String sourceUrl : sourceUrls) {
            if (sourceUrl == null || sourceUrl.isBlank() || sourceUrl.length() > 2048) {
                throw new IllegalArgumentException("空欄または長すぎるZIP URLがあります。");
            }
            URI uri = IsjService.validateOfficialZipUrl(sourceUrl.trim());
            String normalizedUrl = uri.toString();
            if (validated.contains(normalizedUrl)) {
                throw new IllegalArgumentException("同じZIP URLが複数回指定されています。");
            }
            validated.add(normalizedUrl);
        }
        return List.copyOf(validated);
    }

    /**
     * URLを順番に取得・登録し、進捗とファイル別エラーを更新する。
     *
     * @param job 進捗を更新するジョブ
     * @param sourceUrls 検証済みのZIP URL
     * @param surveyYear 整備年度
     * @param level データレベル
     * @param prefectureCode 都道府県コード
     * @param destinationSubdirectory data/isj配下の保存先
     */
    private void run(
            DownloadJob job,
            List<String> sourceUrls,
            String surveyYear,
            String level,
            String prefectureCode,
            String destinationSubdirectory) {
        job.markRunning();
        int successfulFiles = 0;
        try {
            for (int index = 0; index < sourceUrls.size(); index++) {
                int fileIndex = index;
                String sourceUrl = sourceUrls.get(index);
                String fileName = Path.of(URI.create(sourceUrl).getPath())
                        .getFileName().toString();
                job.beginFile(index, fileName);
                IsjService.DownloadResult result = isjService.downloadAndImport(
                        sourceUrl,
                        surveyYear,
                        level,
                        prefectureCode,
                        destinationSubdirectory,
                        (received, total, phase) -> job.updateFileProgress(
                                fileIndex, received, total, phase));
                if (result.succeeded()) {
                    successfulFiles++;
                } else {
                    job.addError(fileName + ": " + result.errorMessage());
                }
                job.finishFile(index + 1);
            }
            job.complete(successfulFiles);
        } catch (RuntimeException exception) {
            job.fail(exception.getMessage());
        }
    }

    /**
     * 1時間以上前に完了した進捗記録を除去する。
     */
    private void purgeExpiredJobs() {
        Instant cutoff = Instant.now().minus(Duration.ofHours(1));
        jobs.entrySet().removeIf(entry -> {
            Instant finishedAt = entry.getValue().finishedAt();
            return finishedAt != null && finishedAt.isBefore(cutoff);
        });
    }

    /**
     * ブラウザーへ返すジョブ進捗。
     *
     * @param id ジョブID
     * @param state QUEUED、RUNNING、COMPLETED、COMPLETED_WITH_ERRORS、FAILEDのいずれか
     * @param percentage 全体進捗率
     * @param completedFiles 処理完了したZIP数
     * @param totalFiles 処理対象のZIP数
     * @param currentFile 現在処理中のZIP名
     * @param message 画面に表示する状況説明
     * @param errors ZIPごとの失敗内容
     */
    public record JobStatus(
            String id,
            String state,
            int percentage,
            int completedFiles,
            int totalFiles,
            String currentFile,
            String message,
            List<String> errors) {
    }

    private final class DownloadJob {
        private final String id;
        private final int totalFiles;
        private final List<String> errors = new ArrayList<>();
        private String state = "QUEUED";
        private int percentage;
        private int completedFiles;
        private String currentFile = "";
        private String message = "ダウンロードを開始します。";
        private Instant finishedAt;

        /**
         * ジョブIDと対象ファイル数を持つキュー済みジョブを作る。
         *
         * @param id ジョブID
         * @param totalFiles 取得対象のZIP数
         */
        private DownloadJob(String id, int totalFiles) {
            this.id = id;
            this.totalFiles = totalFiles;
        }

        /**
         * ジョブを実行中状態にし、開始メッセージを設定する。
         */
        private synchronized void markRunning() {
            state = "RUNNING";
            message = "ダウンロードを開始しました。";
        }

        /**
         * 現在処理するファイル名とファイル番号を進捗に設定する。
         *
         * @param index 0始まりのファイル番号
         * @param fileName 処理対象のZIPファイル名
         */
        private synchronized void beginFile(int index, String fileName) {
            currentFile = fileName;
            message = (index + 1) + "/" + totalFiles + "件目をダウンロードしています。";
        }

        /**
         * 受信済みバイト数またはDB登録段階から全体進捗と状況文を更新する。
         *
         * @param index 0始まりのファイル番号
         * @param received 受信済みバイト数
         * @param total 全体サイズ。不明の場合は0以下
         * @param phase downloadingまたはregistering
         */
        private synchronized void updateFileProgress(
                int index, long received, long total, String phase) {
            double fraction;
            if ("registering".equals(phase)) {
                fraction = 0.95;
                message = (index + 1) + "/" + totalFiles + "件目をデータベースへ登録しています。";
            } else if (total > 0) {
                fraction = Math.min(0.9, 0.9 * received / total);
                message = (index + 1) + "/" + totalFiles + "件目を受信中（"
                        + received + " / " + total + " bytes）。";
            } else {
                fraction = 0;
                message = (index + 1) + "/" + totalFiles + "件目を受信中（"
                        + received + " bytes、全体サイズ不明）。";
            }
            percentage = Math.max(percentage,
                    (int) Math.floor((index + fraction) * 100.0 / totalFiles));
        }

        /**
         * 完了したファイル数に合わせて進捗率と状況文を更新する。
         *
         * @param completed 完了済みZIP数
         */
        private synchronized void finishFile(int completed) {
            completedFiles = completed;
            percentage = Math.max(percentage,
                    (int) Math.floor(completed * 100.0 / totalFiles));
            message = completed + "/" + totalFiles + "件のファイルを処理しました。";
        }

        /**
         * ファイル単位の失敗内容をジョブのエラー一覧へ追加する。
         *
         * @param error 失敗の説明。空の場合は既定メッセージを記録する
         */
        private synchronized void addError(String error) {
            errors.add(error == null || error.isBlank() ? "取得に失敗しました。" : error);
        }

        /**
         * 成功ファイル数に応じて完了状態を確定し、終了時刻を記録する。
         *
         * @param successfulFiles 正常に登録できたZIP数
         */
        private synchronized void complete(int successfulFiles) {
            percentage = 100;
            state = successfulFiles == totalFiles ? "COMPLETED" : "COMPLETED_WITH_ERRORS";
            message = successfulFiles + "/" + totalFiles + "件のファイルを登録しました。";
            finishedAt = Instant.now();
        }

        /**
         * ジョブを失敗状態にし、エラーと終了時刻を記録する。
         *
         * @param error 失敗の説明。空の場合は既定メッセージを記録する
         */
        private synchronized void fail(String error) {
            state = "FAILED";
            message = error == null || error.isBlank() ? "一括取得に失敗しました。" : error;
            errors.add(message);
            finishedAt = Instant.now();
        }

        /**
         * ジョブの終了時刻を返す。未完了の場合は {@code null}。
         *
         * @return ジョブ終了時刻
         */
        private synchronized Instant finishedAt() {
            return finishedAt;
        }

        /**
         * 現在の進捗とエラー一覧を不変の状態スナップショットにする。
         *
         * @return ブラウザーへ返すジョブ進捗
         */
        private synchronized JobStatus snapshot() {
            return new JobStatus(
                    id, state, percentage, completedFiles, totalFiles,
                    currentFile, message, List.copyOf(errors));
        }
    }
}

