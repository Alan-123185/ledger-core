package com.xushu.payengine;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.xushu.payengine.mapper")
public class PayEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(PayEngineApplication.class, args);
    }

}
