package jp.co.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class AreaApplication {

    /**
     * 統合されたGSI関連Webアプリケーションを起動する。
     *
     * @param args Spring Bootへ渡すコマンドライン引数
     */
    public static void main(String[] args) {
        SpringApplication.run(AreaApplication.class, args);
    }
}

