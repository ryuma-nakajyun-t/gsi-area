package jp.co.demo.evidence;

import java.util.Objects;
import java.util.Set;

/**
 * Surefire XMLから読み取った1件分のテスト結果を保持するデータ。
 *
 * @param suite    テストスイート名
 * @param test     テストケース名
 * @param duration 実行時間
 * @param status   実行状態（PASS、FAIL、SKIP、PENDING）
 * @param executed 実行日時
 * @param url      テスト対象のURL
 * @param capture  関連するキャプチャ名。ない場合は空文字
 * @param notes    補足情報
 */
record TestResult(
        String suite,
        String test,
        String duration,
        String status,
        String executed,
        String url,
        String capture,
        String notes) {
    /** Excelエビデンスに出力できるテスト状態の一覧。 */
    private static final Set<String> VALID_STATUSES = Set.of("PASS", "FAIL", "SKIP", "PENDING");

    /**
     * 必須項目と状態名を確認し、不完全な結果データを拒否する。
     */
    TestResult {
        Objects.requireNonNull(suite, "suite");
        Objects.requireNonNull(test, "test");
        Objects.requireNonNull(duration, "duration");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(executed, "executed");
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(capture, "capture");
        Objects.requireNonNull(notes, "notes");
        if (!VALID_STATUSES.contains(status)) {
            throw new IllegalArgumentException("Unsupported test status: " + status);
        }
    }
}
