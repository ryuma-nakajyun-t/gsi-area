# 500msローディングダイアログ ブラウザー確認

このテストプロジェクトは `test/all-screens/program/loading-dialog` にあります。
キャプチャとExcel結果は共通の `test/all-screens/captures` と
`test/all-screens/results` に保存します。

## ディレクトリ階層

- `src/main/java/`: Excelエビデンスブック生成プログラム
- `src/test/java/`: 単体テストとブラウザー統合テスト
- `src/test/resources/`: ブラウザーテスト設定
- `../../captures/`: 全画面キャプチャと共通の保存先
- `../../results/`: 事前テスト仕様書とテスト結果ブックの共通保存先
- `README.md`: テストスイートの説明

## Javaブラウザー操作

- `run-browser-test.ps1`: 最初にテスト仕様書Excelを生成し、成功後にJUnit/Playwrightテストを実行
- `run-evidence.ps1`: 実行済みテスト結果とキャプチャからExcelだけを生成
- `run-all.ps1`: 検証とエビデンス生成を順番に実行
- `../../results/loading-dialog-test-specification-YYYY-MM-DD.xlsx`: 実行前に作成するテスト仕様書。対象、事前条件、手順、期待結果、実行結果、状態を記載
- `../../results/loading-dialog-evidence-YYYY-MM-DD.xlsx`: テスト実行後に作成する結果・キャプチャのエビデンス
- `src/main/java`: 実行用プログラム（Excel生成）
- `src/test/java`: `src/main/java`の各クラスに同名のテストクラスを1つずつ配置
- `CreateLoadingDialogTestSpecification.java` / `CreateLoadingDialogTestSpecificationTest.java`: テスト前の仕様書生成と記載内容を検証
- `CreateLoadingDialogEvidence.java` / `CreateLoadingDialogEvidenceTest.java`: エビデンス生成の起動と出力を検証
- `SurefireTestResultReader.java` / `SurefireTestResultReaderTest.java`: Surefire XMLの読取結果を検証
- `EvidenceWorkbookWriter.java` / `EvidenceWorkbookWriterTest.java`: Excelシート、結果行、画像埋込を検証
- `TestResult.java` / `TestResultTest.java`: テスト結果ステータスの制約を検証
- `src/test/java/.../NavigationLoadingDialogTest.java`: `springboot-area/src/main/resources/static/common/navigation-loading.js`のダイアログ機能を検証する専用テスト
- `src/test/java/.../support/BrowserTestBase.java`: ブラウザー起動、可視カーソル、段階的マウス移動の共通機能
- `src/test/java/.../support/BrowserTestConfig.java`: ブラウザーテストの設定読込
- `src/test/resources/browser-test.properties`: URL、Edge実行ファイル、表示速度、待機時間を設定
- `NavigationLoadingDialogTest.java`はJavaクラスのユニットテストではなく、画面のJavaScript機能に対するブラウザー統合テストです
- ブラウザー共通基盤は `support/` に置き、テスト対象クラスとの1対1対応から分離します

## 保存日時

- 2026-12-28

## 確認環境

- URL: `http://localhost:8080/area-sql`
- サーバー: ポート8080
- ブラウザー: Microsoft Edge互換のブラウザー自動操作
- 関連実装:
  - `navigation-loading.js`: 500ms遅延タイマー
  - `system.css`: ダイアログとスピナーの配色

## 保存キャプチャ

- `YYYY-MM-DD-01-area-sql-normal.png`: 通常表示の面積SQL生成画面
- `YYYY-MM-DD-02-loading-dialog-visible-500ms-implementation.png`: 実DOMで表示確認したローディングダイアログ
- `YYYY-MM-DD-03-area-sql-after-dialog-close.png`: ダイアログを閉じた通常画面
- `YYYY-MM-DD-04-home-normal.png`: ホーム画面

## 注意

- ダイアログの表示キャプチャは実DOMの `showModal()` による表示確認です。
- MySQL権限エラーやDB接続には触れていません。
