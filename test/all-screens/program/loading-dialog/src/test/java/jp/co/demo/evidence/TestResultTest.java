package jp.co.demo.evidence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * テスト結果データが許可された状態だけを受け付けることを確認する。
 */
class TestResultTest {
    /**
     * PASS、FAIL、SKIP、PENDINGを有効な状態として受け付ける。
     */
    @Test
    void acceptsSupportedStatuses() {
        // 事前準備
        for (String status : new String[] {"PASS", "FAIL", "SKIP", "PENDING"}) {
            // 検証
            assertDoesNotThrow(() -> result(status));
        }
    }

    /**
     * 定義されていない状態名を指定すると入力エラーにする。
     */
    @Test
    void rejectsUnsupportedStatus() {
        // 事前準備
        // 検証
        assertThrows(IllegalArgumentException.class, () -> result("UNKNOWN"));
    }

    /**
     * 他の項目を固定して、指定した状態名のテスト結果を作る。
     *
     * @param status 確認対象の状態名
     * @return 作成したテスト結果
     */
    private static TestResult result(String status) {
        return new TestResult(
                "Suite", "test", "0.1 s", status,
                "2026-12-28T00:00:00", "http://localhost:8080", "", "");
    }
}

