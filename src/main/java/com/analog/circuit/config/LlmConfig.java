package com.analog.circuit.config;

import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LlmConfig {
    @Bean
    @ConditionalOnExpression("'${app.llm.api-key:}' != ''")
    OpenAiChatModel chatModel(@Value("${app.llm.api-key}") String apiKey,
                              @Value("${app.llm.base-url}") String baseUrl,
                              @Value("${app.llm.model}") String model) {
        return OpenAiChatModel.builder().apiKey(apiKey).baseUrl(baseUrl).modelName(model).build();
    }
}
