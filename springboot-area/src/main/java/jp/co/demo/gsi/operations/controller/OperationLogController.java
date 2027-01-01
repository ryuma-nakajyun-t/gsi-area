package jp.co.demo.gsi.operations.controller;

import jp.co.demo.gsi.operations.service.OperationLogService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * 位置参照情報と気象データの操作履歴を表示する。
 */
@Controller
public class OperationLogController {
    private final OperationLogService operationLogService;

    /**
     * 操作履歴の検索サービスを設定する。
     *
     * @param operationLogService 各システムの登録履歴を集約するサービス
     */
    public OperationLogController(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    /**
     * 直近の操作履歴をシステム・状態で絞り込んで表示する。
     *
     * @param system 参照元。all、isj、weatherのいずれか
     * @param status 処理状態。all、success、failure、runningのいずれか
     * @param page 1始まりのページ番号
     * @param model テンプレートに渡す画面データ
     * @return 操作ログ画面
     */
    @GetMapping("/operations/logs")
    public String index(
            @RequestParam(defaultValue = "all") String system,
            @RequestParam(defaultValue = "all") String status,
            @RequestParam(defaultValue = "1") long page,
            Model model) {
        try {
            model.addAttribute(
                    "logPage", operationLogService.findPage(system, status, page));
            return "operation-logs";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }
}

