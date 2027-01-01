package jp.co.demo.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    /**
     * 指定処理を実行する。
     */
    @GetMapping("/")
    public String index() {
        return "home";
    }
}

