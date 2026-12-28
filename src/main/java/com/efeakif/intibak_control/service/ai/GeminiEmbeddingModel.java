package com.efeakif.intibak_control.service.ai;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;

@Component
public class GeminiEmbeddingModel extends AbstractEmbeddingModel {

    private static final int MAX_BATCH_SIZE = 100;
    private static final int FULL_DIMENSIONS = 3072;

    private final RestClient restClient;
    private final String model;
    private final int dimensions;

    public GeminiEmbeddingModel(
            RestClient.Builder restClientBuilder,
            @Value("${spring.ai.openai.base-url:https://generativelanguage.googleapis.com/v1beta/openai/}") String baseUrl,
            @Value("${spring.ai.openai.api-key}") String apiKey,
            @Value("${gemini.embedding.model:gemini-embedding-001}") String model,
            @Value("${gemini.embedding.dimensions:1536}") int dimensions) {
        String normalizedBaseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.restClient = restClientBuilder
                .baseUrl(normalizedBaseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.model = model;
        this.dimensions = dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        Assert.notNull(request, "EmbeddingRequest must not be null");
        List<String> instructions = request.getInstructions();
        if (instructions == null || instructions.isEmpty()) {
            return new EmbeddingResponse(List.of(), new EmbeddingResponseMetadata(this.model, new EmptyUsage()));
        }

        List<Embedding> embeddings = new ArrayList<>(instructions.size());
        String responseModel = this.model;

        for (int start = 0; start < instructions.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(start + MAX_BATCH_SIZE, instructions.size());
            List<String> batch = instructions.subList(start, end);

            GeminiEmbeddingApiRequest apiRequest = new GeminiEmbeddingApiRequest(
                    this.model, batch, this.dimensions);

            GeminiEmbeddingApiResponse apiResponse = this.restClient.post()
                    .uri("/embeddings")
                    .body(apiRequest)
                    .retrieve()
                    .body(GeminiEmbeddingApiResponse.class);

            if (apiResponse == null || apiResponse.data() == null) {
                throw new IllegalStateException("Gemini embedding API returned an empty response");
            }
            if (apiResponse.model() != null && !apiResponse.model().isBlank()) {
                responseModel = apiResponse.model();
            }

            List<GeminiEmbeddingData> data = apiResponse.data();
            for (int i = 0; i < data.size(); i++) {
                float[] vector = data.get(i).embedding();
                if (this.dimensions < FULL_DIMENSIONS) {
                    vector = normalizeL2(vector);
                }
                embeddings.add(new Embedding(vector, start + i));
            }
        }

        return new EmbeddingResponse(embeddings, new EmbeddingResponseMetadata(responseModel, new EmptyUsage()));
    }

    @Override
    public float[] embed(Document document) {
        Assert.notNull(document, "Document must not be null");
        return this.embed(document.getFormattedContent(MetadataMode.EMBED));
    }

    @Override
    public int dimensions() {
        return this.dimensions;
    }

    private float[] normalizeL2(float[] vector) {
        double sumSquares = 0.0;
        for (float v : vector) {
            sumSquares += (double) v * v;
        }
        double norm = Math.sqrt(sumSquares);
        if (norm == 0.0) {
            return vector;
        }
        float[] normalized = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            normalized[i] = (float) (vector[i] / norm);
        }
        return normalized;
    }

    private record GeminiEmbeddingApiRequest(String model, List<String> input, Integer dimensions) {
    }

    private record GeminiEmbeddingApiResponse(String model, List<GeminiEmbeddingData> data) {
    }

    private record GeminiEmbeddingData(Integer index, float[] embedding) {
    }
}
