package com.smartbiz.service;

import com.smartbiz.exception.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;

@Component
public class HttpAiPredictionClient implements AiPredictionClient {

    private final RestClient restClient;
    private final String aiServiceUrl;

    public HttpAiPredictionClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.ai-service.url:http://localhost:8000}") String aiServiceUrl
    ) {
        this.aiServiceUrl = aiServiceUrl;
        HttpClient http11Client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.restClient = restClientBuilder
                .baseUrl(aiServiceUrl)
                .requestFactory(new JdkClientHttpRequestFactory(http11Client))
                .build();
    }

    @Override
    public AiPredictionResult predictBakeryDemand(AiPredictionCommand command) {
        try {
            AiPredictionResult result = restClient.post()
                    .uri("/api/ml/bakery/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command)
                    .retrieve()
                    .body(AiPredictionResult.class);

            if (result == null) {
                throw new ServiceUnavailableException(
                        "Python AI prediction service returned an empty response", null
                );
            }
            return result;
        } catch (RestClientException ex) {
            throw new ServiceUnavailableException(
                    "Python AI prediction service is unavailable at " + aiServiceUrl
                            + ". Ensure FastAPI is running on port 8000.",
                    ex
            );
        }
    }
}
