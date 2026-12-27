package jp.co.demo.area.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import jp.co.demo.area.entity.N03FeatureCollection;
import jp.co.demo.area.entity.N03Prefecture;
import jp.co.demo.area.service.N03BoundaryService;

/**
 * 行政区域図の表示と地図用境界データの取得を提供するコントローラー。
 */
@Controller
public class N03MapController {

    private final N03BoundaryService n03BoundaryService;

    public N03MapController(N03BoundaryService n03BoundaryService) {
        this.n03BoundaryService = n03BoundaryService;
    }

    @GetMapping("/map")
    public String map(Model model) {
        List<N03Prefecture> prefectures = n03BoundaryService.findPrefectures();
        model.addAttribute("prefectures", prefectures);
        return "n03-map";
    }

    @GetMapping(path = "/api/n03/{prefectureCode}", produces = "application/geo+json")
    @ResponseBody
    public N03FeatureCollection boundaries(@PathVariable String prefectureCode) {
        if (!prefectureCode.matches("[0-9]{2}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid prefecture code");
        }
        return n03BoundaryService.findByPrefectureCode(prefectureCode);
    }
}
