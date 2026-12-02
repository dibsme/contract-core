package kr.go.easy.contract;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EasyContractCoreApplication {
    public static void main(String[] args) {
        SpringApplication.run(EasyContractCoreApplication.class, args);
    }
}
