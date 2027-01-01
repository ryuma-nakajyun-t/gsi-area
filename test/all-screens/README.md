# 全画面キャプチャ証跡

## 概要

`springboot-area` の主要画面をブラウザーで開き、トリミングなしの全ページPNGを保存します。
保存したPNGとルート・HTTP状態を一覧シートと画像シートへ埋め込んだExcelブックも生成します。

## 保存先

- `captures/`: PNGキャプチャ
- `results/`: Excelブック
- `program/`: 実行プログラムと起動スクリプト

## 実行

```powershell
Set-Location C:\git\gsi-area\test\all-screens\program
.\run-all-screens.ps1
```

スクリプトは `http://localhost:8080/` を確認し、起動していない場合は
`springboot-area` を自動起動してから全画面を巡回します。
既に起動している場合はアプリを停止せず、そのままキャプチャします。

## 対象画面

- ホーム
- 都道府県代表地点
- 位置参照データ
- 行政区域図
- 面積一覧
- 面積詳細
- 面積SQL生成
- 全国気象データ取得
- 気象データ一覧
- 気象データ運用状況
- 操作ログ
- 気象データ画面

MySQL環境変数未設定時は、その画面のHTTPエラー状態とエラー画面をキャプチャします。

## ローディングダイアログのブラウザーテスト

専用のPlaywrightテストとExcelエビデンス生成プログラムは
`program/loading-dialog/` にあります。共通の `captures/` と `results/` に
キャプチャおよびテスト仕様書・結果ブックを保存します。

```powershell
Set-Location C:\git\gsi-area\test\all-screens\program\loading-dialog
.\run-all.ps1
```
