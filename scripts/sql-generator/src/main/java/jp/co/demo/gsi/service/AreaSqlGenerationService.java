package jp.co.demo.gsi.service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Service;

import jp.co.demo.gsi.client.GsiAreaSourceClient;
import jp.co.demo.gsi.model.AreaRecord;
import jp.co.demo.gsi.parser.GsiAreaCsvParser;
import jp.co.demo.gsi.writer.AreaSqlWriter;

@Service
public class AreaSqlGenerationService {

    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final GsiAreaSourceClient sourceClient;
    private final GsiAreaCsvParser csvParser;
    private final AreaSqlWriter sqlWriter;

    /**
     * インスタンスを初期化する。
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
     * Generates the result data.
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
