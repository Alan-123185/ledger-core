package com.xushu.payengine;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.xushu.payengine.mapper")
@EnableScheduling
public class PayEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(PayEngineApplication.class, args);
    }

}
