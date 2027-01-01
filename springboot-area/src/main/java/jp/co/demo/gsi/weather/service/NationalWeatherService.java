package jp.co.demo.gsi.weather.service;

import java.io.IOException;
import java.util.List;

import jp.co.demo.gsi.weather.model.WeatherDownloadForm;
import jp.co.demo.gsi.weather.model.WeatherRegion;
import jp.co.demo.gsi.weather.model.WeatherStation;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 全国観測所の選択と気象CSV取得処理を統合するサービス。
 */
@Service
public class NationalWeatherService {

    private final JmaStationCatalogClient stationCatalogClient;
    private final WeatherDataDownloadService downloadService;
    private final WeatherCsvRepository csvRepository;

    /**
     * 全国観測所の選択、気象データ取得、ファイル登録処理に必要な依存を設定する。
     *
     * @param stationCatalogClient 観測地域・観測所一覧の取得クライアント
     * @param downloadService 気象庁CSVの取得・分割処理を行うサービス
     * @param csvRepository 気象ファイルのMySQL登録処理を行うリポジトリ
     */
    public NationalWeatherService(
            JmaStationCatalogClient stationCatalogClient,
            WeatherDataDownloadService downloadService,
            WeatherCsvRepository csvRepository) {
        this.stationCatalogClient = stationCatalogClient;
        this.downloadService = downloadService;
        this.csvRepository = csvRepository;
    }

    /**
     * 気象庁から観測地域一覧を取得する。
     *
     * @return 地域コードと地域名の一覧
     * @throws IOException 気象庁との通信に失敗した場合
     * @throws InterruptedException 気象庁への通信が中断された場合
     */
    public List<WeatherRegion> findRegions() throws IOException, InterruptedException {
        return stationCatalogClient.findRegions();
    }

    /**
     * 指定地域の利用可能な観測所一覧を取得する。
     *
     * @param regionId 2桁の地域コード
     * @return 観測所コードと観測所名の一覧
     * @throws IOException 気象庁との通信に失敗した場合
     * @throws InterruptedException 気象庁への通信が中断された場合
     * @throws IllegalArgumentException 地域コードまたは観測所条件が不正な場合
     */
    public List<WeatherStation> findStations(String regionId)
            throws IOException, InterruptedException {
        return stationCatalogClient.findStations(regionId);
    }

    /**
     * 選択した観測所の気象データCSVまたはZIPを取得する。
     *
     * @param form 取得期間と気象項目を含むフォーム
     * @param regionId 選択した地域コード
     * @param stationId 選択した観測所コード
     * @return 気象庁から取得したファイルとファイル情報
     * @throws IOException 気象庁との通信または出力生成に失敗した場合
     * @throws InterruptedException 気象庁への通信が中断された場合
     * @throws IllegalArgumentException 地域、観測所、またはフォームが不正な場合
     */
    public WeatherDownload download(
            WeatherDownloadForm form,
            String regionId,
            String stationId) throws IOException, InterruptedException {
        WeatherStation station = requireStation(regionId, stationId);
        return downloadService.download(form, station.id());
    }

    /**
     * ローカルの気象CSVまたはZIPをMySQLへ登録する。
     *
     * @param file 登録するCSVまたはZIPのアップロードデータ
     * @param form 登録対象期間と気象項目を含むフォーム
     * @param regionId 選択した地域コード
     * @param stationId 選択した観測所コード
     * @return 登録したファイルの情報
     * @throws IOException アップロードファイルの読み込みに失敗した場合
     * @throws InterruptedException 観測所一覧の取得が中断された場合
     * @throws IllegalArgumentException ファイル、地域、観測所、またはフォームが不正な場合
     * @throws IllegalStateException 気象データ用MySQL接続が設定されていない場合
     */
    public WeatherDownload importFile(
            MultipartFile file,
            WeatherDownloadForm form,
            String regionId,
            String stationId) throws IOException, InterruptedException {
        csvRepository.assertConfigured();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("登録するCSVまたはZIPファイルを選択してください");
        }
        if (file.getSize() > 200L * 1024 * 1024) {
            throw new IllegalArgumentException("アップロード可能なファイルサイズは200MBまでです");
        }

        String originalName = file.getOriginalFilename();
        String fileName = originalName == null ? "" : originalName.replace("\\", "/");
        fileName = fileName.substring(fileName.lastIndexOf('/') + 1);
        String lowerName = fileName.toLowerCase();
        if (!lowerName.endsWith(".csv") && !lowerName.endsWith(".zip")) {
            throw new IllegalArgumentException("CSVまたはZIPファイルを選択してください");
        }
        if (fileName.isBlank()) {
            throw new IllegalArgumentException("ファイル名を確認できません");
        }

        downloadService.validate(form);
        WeatherStation station = requireStation(regionId, stationId);
        String contentType = lowerName.endsWith(".zip")
                ? "application/zip"
                : "text/csv";
        WeatherDownload download = new WeatherDownload(
                fileName,
                contentType,
                file.getBytes(),
                0);
        csvRepository.upsert(
                station,
                form.getStartDate(),
                form.getEndDate(),
                form.getElementCodes(),
                download);
        return download;
    }

    /**
     * 入力された地域コードと観測所コードが対応する有効な観測所か検証する。
     *
     * @param regionId 検証対象の地域コード
     * @param stationId 検証対象の観測所コード
     * @return 気象庁一覧から取得した観測所情報
     * @throws IOException 気象庁との通信に失敗した場合
     * @throws InterruptedException 気象庁への通信が中断された場合
     * @throws IllegalArgumentException 観測所コードまたは地域との対応が不正な場合
     *
     * @param regionId 選択した地域コード
     * @param stationId 選択した観測所コード
     * @return 登録したファイルの情報
     * @throws IOException ファイルの読み込みに失敗した場合
     * @throws InterruptedException 観測所一覧の取得が中断された場合
     * @throws IllegalArgumentException ファイル、地域、観測所、またはフォームが不正な場合
     */
    private WeatherStation requireStation(String regionId, String stationId)
            throws IOException, InterruptedException {
        if (stationId == null || !stationId.matches("[a-zA-Z][0-9]{4,5}")) {
            throw new IllegalArgumentException("観測所を選択してください");
        }
        return stationCatalogClient.findStations(regionId).stream()
                .filter(station -> station.id().equals(stationId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "選択した観測所は地域一覧にありません。地域から選び直してください"));
    }
}

