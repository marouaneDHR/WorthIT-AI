package org.example.worthit_ai;

import org.example.worthit_ai.marketplace.MarketplaceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(MarketplaceProperties.class)
public class WorthItAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorthItAiApplication.class, args);
    }

}
