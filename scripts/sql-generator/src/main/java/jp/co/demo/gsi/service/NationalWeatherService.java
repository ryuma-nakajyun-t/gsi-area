package jp.co.demo.gsi.service;

import java.io.IOException;
import java.util.List;

import jp.co.demo.gsi.model.WeatherDownloadForm;
import jp.co.demo.gsi.model.WeatherRegion;
import jp.co.demo.gsi.model.WeatherStation;
import org.springframework.stereotype.Service;

@Service
public class NationalWeatherService {

    private final JmaStationCatalogClient stationCatalogClient;
    private final WeatherDataDownloadService downloadService;
    private final WeatherCsvRepository csvRepository;

    /**
     * インスタンスを初期化する。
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
     * 検索条件に一致する内容を取得する。
     */
    public List<WeatherRegion> findRegions() throws IOException, InterruptedException {
        return stationCatalogClient.findRegions();
    }

    /**
     * 検索条件に一致する内容を取得する。
     */
    public List<WeatherStation> findStations(String regionId)
            throws IOException, InterruptedException {
        return stationCatalogClient.findStations(regionId);
    }

    /**
     * 対象データをダウンロードする。
     */
    public WeatherDownload download(
            WeatherDownloadForm form,
            String regionId,
            String stationId) throws IOException, InterruptedException {
        WeatherStation station = requireStation(regionId, stationId);
        return downloadService.download(form, station.id());
    }

    /**
     * Imports the target data.
     */
    public WeatherDownload importToDatabase(
            WeatherDownloadForm form,
            String regionId,
            String stationId) throws IOException, InterruptedException {
        csvRepository.assertConfigured();
        WeatherStation station = requireStation(regionId, stationId);
        WeatherDownload download = downloadService.download(form, station.id());
        csvRepository.upsert(
                station,
                form.getStartDate(),
                form.getEndDate(),
                form.getElementCodes(),
                download);
        return download;
    }

    /**
     * 指定処理を実行する。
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

