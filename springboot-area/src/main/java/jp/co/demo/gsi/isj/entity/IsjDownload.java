package jp.co.demo.gsi.isj.entity;

import java.time.LocalDateTime;

/**
 * 位置参照情報ZIPの取得・登録処理履歴。
 *
 * @param id 履歴レコードID
 * @param sourceUrl ZIPの取得元URLまたはアップロード識別子
 * @param surveyYear 整備年度
 * @param level データレベル
 * @param prefectureCode 対象都道府県コード。全国の場合は {@code null}
 * @param status 取得・登録処理の状態
 * @param sourceFileName 保存または取り込んだファイル名
 * @param importedCount データベースへ登録した件数
 * @param errorMessage 失敗時のエラーメッセージ
 * @param startedAt 処理開始日時
 * @param finishedAt 処理終了日時。処理中の場合は {@code null}
 */
public record IsjDownload(
                long id,
                String sourceUrl,
                String surveyYear,
                String level,
                String prefectureCode,
                String status,
                String sourceFileName,
                int importedCount,
                String errorMessage,
                LocalDateTime startedAt,
                LocalDateTime finishedAt) {
}

