package com.analog.circuit;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.analog.circuit")
public class CircuitAgentApplication {
    public static void main(String[] args) {
        SpringApplication.run(CircuitAgentApplication.class, args);
    }
}
