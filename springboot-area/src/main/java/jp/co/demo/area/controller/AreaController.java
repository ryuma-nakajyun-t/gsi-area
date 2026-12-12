package jp.co.demo.area.controller;

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import jp.co.demo.area.entity.Area;
import jp.co.demo.area.service.AreaService;

@Controller
public class AreaController {

    private final AreaService areaService;

    public AreaController(AreaService areaService) {
        this.areaService = areaService;
    }

    @GetMapping({ "/", "/areas" })
    public String index(Model model) {
        List<Area> areas = areaService.findLatestSurvey();
        model.addAttribute("areas", areas);
        model.addAttribute("areaCount", areas.size());
        return "areas";
    }
}
