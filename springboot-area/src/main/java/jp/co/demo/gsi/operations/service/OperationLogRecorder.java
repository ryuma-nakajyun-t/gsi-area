package jp.co.demo.gsi.operations.service;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * 外部システムとのデータ取得をアプリ内メモリへ記録する。
 */
@Component
public class OperationLogRecorder {
    private static final int MAX_ENTRIES = 500;
    private final Deque<OperationLogService.OperationLogEntry> entries =
            new ArrayDeque<>();

    /**
     * 操作結果を新しい順に記録し、保持件数を直近 {@value #MAX_ENTRIES} 件に制限する。
     *
     * @param systemKey 絞り込み用のシステム識別子
     * @param systemLabel 画面表示するシステム名
     * @param action 実行内容
     * @param statusKey 絞り込み用の状態識別子
     * @param statusLabel 画面表示する状態
     * @param detail 条件や登録内容
     * @param fileName 取得したファイル名またはURL
     * @param errorMessage 失敗時のエラー内容
     */
    public synchronized void record(
            String systemKey,
            String systemLabel,
            String action,
            String statusKey,
            String statusLabel,
            String detail,
            String fileName,
            String errorMessage) {
        entries.addFirst(new OperationLogService.OperationLogEntry(
                LocalDateTime.now(),
                systemKey,
                systemLabel,
                action,
                statusKey,
                statusLabel,
                detail,
                fileName,
                errorMessage));
        while (entries.size() > MAX_ENTRIES) {
            entries.removeLast();
        }
    }

    /**
     * 記録済みの操作ログを新しい順の独立したリストとして返す。
     *
     * @return メモリー内に保持している操作ログのスナップショット
     */
    public synchronized List<OperationLogService.OperationLogEntry> findAll() {
        return new ArrayList<>(entries);
    }
}
