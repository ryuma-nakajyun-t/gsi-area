package jp.co.demo.gsi.n03.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import jp.co.demo.gsi.n03.entity.N03FeatureCollection;
import jp.co.demo.gsi.n03.entity.N03Prefecture;
import jp.co.demo.gsi.n03.service.N03BoundaryService;

/**
 * 行政区域図の表示と地図用境界データの取得を提供するコントローラー。
 */
@Controller
public class N03MapController {

    private final N03BoundaryService n03BoundaryService;

    /**
     * 都道府県一覧と境界データを提供するサービスを設定する。
     *
     * @param n03BoundaryService N03行政区域データのサービス
     */
    public N03MapController(N03BoundaryService n03BoundaryService) {
        this.n03BoundaryService = n03BoundaryService;
    }

    /**
     * 都道府県選択用一覧を画面モデルへ設定し、行政区域地図を表示する。
     *
     * @param model 都道府県一覧を渡す画面モデル
     * @return 行政区域地図テンプレート名
     */
    @GetMapping("/map")
    public String map(
            @RequestParam(required = false) String prefectureCode,
            Model model) {
        List<N03Prefecture> prefectures = n03BoundaryService.findPrefectures();
        model.addAttribute("prefectures", prefectures);
        String selectedPrefectureCode = prefectures.stream()
                .map(N03Prefecture::code)
                .filter(code -> code.equals(prefectureCode))
                .findFirst()
                .orElse(null);
        model.addAttribute("selectedPrefectureCode", selectedPrefectureCode);
        return "n03-map";
    }

    /**
     * 指定都道府県の簡略化済み行政区域境界をGeoJSONで返す。
     *
     * @param prefectureCode 2桁の都道府県コード
     * @return 指定都道府県のGeoJSON FeatureCollection
     * @throws ResponseStatusException 都道府県コードが2桁数字でない場合は400
     */
    @GetMapping(path = "/api/n03/{prefectureCode}", produces = "application/geo+json")
    @ResponseBody
    public N03FeatureCollection boundaries(@PathVariable String prefectureCode) {
        if (!prefectureCode.matches("[0-9]{2}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid prefecture code");
        }
        return n03BoundaryService.findByPrefectureCode(prefectureCode);
    }
}

