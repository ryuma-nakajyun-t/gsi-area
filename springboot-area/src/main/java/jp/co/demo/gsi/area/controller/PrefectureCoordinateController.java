package jp.co.demo.gsi.area.controller;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

import jp.co.demo.gsi.area.model.PrefectureCoordinate;
import jp.co.demo.gsi.area.model.PrefectureCoordinateSort;
import jp.co.demo.gsi.area.model.PrefectureRegion;
import jp.co.demo.gsi.area.service.PrefectureCoordinateService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 都道府県の代表地点と座標を表示する。
 */
@Controller
public class PrefectureCoordinateController {

    private final PrefectureCoordinateService prefectureCoordinateService;

    /**
     * 都道府県代表地点の読み込みサービスを設定する。
     *
     * @param prefectureCoordinateService 都道府県座標を提供するサービス
     */
    public PrefectureCoordinateController(PrefectureCoordinateService prefectureCoordinateService) {
        this.prefectureCoordinateService = prefectureCoordinateService;
    }

    /**
     * 同梱CSVから都道府県の代表地点・座標一覧を表示する。
     *
     * @param region 絞り込む地方区分。未指定の場合は全都道府県を表示
     * @param sort 一覧の並び替え項目
     * @param direction 並び替え順
     * @param model 都道府県座標一覧を格納する画面モデル
     * @return 都道府県座標テンプレート名
     * @throws IOException CSVの読み込みまたは形式検証に失敗した場合
     */
    @GetMapping({ "/pref", "/index" })
    public String index(
            @RequestParam(required = false) PrefectureRegion region,
            @RequestParam(defaultValue = "PREFECTURE_CODE") PrefectureCoordinateSort sort,
            @RequestParam(defaultValue = "ASC") PrefectureCoordinateSort.Direction direction,
            Model model)
            throws IOException {
        List<PrefectureCoordinate> prefectures = prefectureCoordinateService.findAll().stream()
                .filter(prefecture -> region == null || region.includes(prefecture.prefectureCode()))
                .sorted(comparator(sort, direction))
                .toList();
        model.addAttribute("prefectures", prefectures);
        model.addAttribute("regions", List.of(PrefectureRegion.values()));
        model.addAttribute("selectedRegion", region);
        model.addAttribute("sort", sort);
        model.addAttribute("direction", direction);
        return "prefecture-coordinates";
    }

    private Comparator<PrefectureCoordinate> comparator(
            PrefectureCoordinateSort sort, PrefectureCoordinateSort.Direction direction) {
        Comparator<PrefectureCoordinate> comparator = switch (sort) {
            case PREFECTURE_CODE -> Comparator.comparingInt(PrefectureCoordinate::prefectureCode);
            case PREFECTURE_NAME -> Comparator.comparing(PrefectureCoordinate::prefectureName);
            case CITY_NAME -> Comparator.comparing(PrefectureCoordinate::cityName);
            case LATITUDE -> Comparator.comparingDouble(PrefectureCoordinate::latitudeDecimal);
            case LONGITUDE -> Comparator.comparingDouble(PrefectureCoordinate::longitudeDecimal);
        };
        return direction == PrefectureCoordinateSort.Direction.DESC
                ? comparator.reversed()
                : comparator;
    }
}

