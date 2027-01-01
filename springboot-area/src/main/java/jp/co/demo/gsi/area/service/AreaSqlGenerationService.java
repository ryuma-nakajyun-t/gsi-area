package jp.co.demo.gsi.area.service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Service;

import jp.co.demo.gsi.area.client.GsiAreaSourceClient;
import jp.co.demo.gsi.area.model.AreaRecord;
import jp.co.demo.gsi.area.model.GeneratedSql;
import jp.co.demo.gsi.area.parser.GsiAreaCsvParser;
import jp.co.demo.gsi.area.writer.AreaSqlWriter;

/**
 * 国土地理院の面積CSVから、MySQLへ登録する面積データSQLを生成するサービス。
 */
@Service
public class AreaSqlGenerationService {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final GsiAreaSourceClient sourceClient;
    private final GsiAreaCsvParser csvParser;
    private final AreaSqlWriter sqlWriter;

    /**
     * 面積SQL生成に必要な取得、解析、出力コンポーネントを設定する。
     *
     * @param sourceClient 国土地理院の面積CSVと出典情報を取得するクライアント
     * @param csvParser 面積CSVを解析して登録レコードへ変換するパーサー
     * @param sqlWriter 面積レコードから登録用SQLを生成するライター
     */
    public AreaSqlGenerationService(
            GsiAreaSourceClient sourceClient,
            GsiAreaCsvParser csvParser,
            AreaSqlWriter sqlWriter) {
        this.sourceClient = sourceClient;
        this.csvParser = csvParser;
        this.sqlWriter = sqlWriter;
    }

    /**
     * 指定した調査日の面積CSVを取得し、登録用SQLと生成ファイル名を作成する。
     *
     * <p>国土地理院の掲載ページから対象CSVを検索し、CSVの解析、登録レコードの作成、
     * SQL生成を順番に実行する。生成日をファイル名へ反映するため、調査日は
     * {@code yyyyMMdd}形式の日付文字列へ変換する。</p>
     *
     * @param surveyDate 面積調査日。対応するCSVの対象日列が存在する日付を指定する
     * @param userName 面積データ登録を実施するユーザー名。生成SQLの登録者情報に設定する
     * @return ファイル名、SQL本文、登録対象件数、取得元CSVのURLを含む生成結果
     * @throws IOException 国土地理院の掲載ページまたはCSVを取得できない場合、
     *                     指定日の対象CSVが見つからない場合、またはCSV解析に失敗した場合
     * @throws InterruptedException 国土地理院へのHTTP通信が中断された場合
     * @throws IllegalArgumentException CSVに有効な登録対象データがない場合、
     *                                  または調査日や出典情報に矛盾がある場合
     */
    public GeneratedSql generate(LocalDate surveyDate, String userName)
            throws IOException, InterruptedException {
        GsiAreaSourceClient.SourceDataset dataset = sourceClient.findCsvForDate(surveyDate);
        List<AreaRecord> areas = csvParser.parse(
                dataset.csv(),
                surveyDate,
                sourceClient.sourceName(surveyDate),
                sourceClient.pdfUrl(surveyDate),
                userName);
        String fileName = "insert_tbl_area_"
                + surveyDate.format(FILE_DATE)
                + ".sql";
        return new GeneratedSql(fileName, sqlWriter.generate(areas), areas.size(), dataset.csvUrl());
    }
}

