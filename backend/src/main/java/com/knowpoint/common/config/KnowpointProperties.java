package com.knowpoint.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "knowpoint")
public class KnowpointProperties {

    private Jwt jwt = new Jwt();
    private Ai ai = new Ai();
    private Demo demo = new Demo();

    @Data
    public static class Jwt {
        private String secret;
        private long expireHours = 24;
    }

    @Data
    public static class Ai {
        /** deepseek | mock | auto */
        private String provider = "auto";
        private String baseUrl = "https://api.deepseek.com";
        private String apiKey;
        private String model = "deepseek-chat";
        private int timeoutSeconds = 60;
        private int maxQuestionBatch = 20;
    }

    @Data
    public static class Demo {
        private boolean seedSampleBank = true;
    }
}
