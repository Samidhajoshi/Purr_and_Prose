package com.purrprose.ml;

import com.purrprose.common.exception.ApiException;
import com.purrprose.config.AppProperties;
import com.purrprose.ml.MlDtos.Classification;
import com.purrprose.ml.MlDtos.ClassifyRequest;
import com.purrprose.ml.MlDtos.ExplainRequest;
import com.purrprose.ml.MlDtos.Recommendation;
import com.purrprose.ml.MlDtos.RecommendRequest;
import com.purrprose.ml.MlDtos.RecommendResponse;
import com.purrprose.ml.MlDtos.SimilarRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * HTTP client for the Python ML service. All ranking and classification logic lives there; this class only
 * transports requests and turns transport failures into clear API errors (503 when the service is down).
 */
@Component
public class MlClient {

    private static final Logger log = LoggerFactory.getLogger(MlClient.class);

    private final RestClient http;

    public MlClient(AppProperties props, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(2));
        timeouts.setReadTimeout(Duration.ofSeconds(30)); // full-text classification can take a few seconds
        RestClient.Builder b = builder.baseUrl(props.mlService().baseUrl()).requestFactory(timeouts);
        String key = props.mlService().apiKey();
        if (key != null && !key.isBlank()) {
            b.defaultHeader("X-Service-Key", key);
        }
        this.http = b.build();
    }

    public RecommendResponse recommend(RecommendRequest request) {
        return call(() -> http.post().uri("/recommend").body(request).retrieve().body(RecommendResponse.class));
    }

    public List<Recommendation> similar(SimilarRequest request) {
        return call(() -> http.post().uri("/similar").body(request).retrieve()
                .body(new ParameterizedTypeReference<List<Recommendation>>() { }));
    }

    public Recommendation explain(ExplainRequest request) {
        return call(() -> http.post().uri("/explain").body(request).retrieve().body(Recommendation.class));
    }

    /** Empty when the book has no usable text (the service answers 422) — the book stays unclassified. */
    public Optional<Classification> classify(Long bookId) {
        try {
            return Optional.ofNullable(call(() -> http.post().uri("/classify").body(new ClassifyRequest(bookId))
                    .retrieve().body(Classification.class)));
        } catch (ApiException e) {
            if (e.getStatus() == HttpStatus.UNPROCESSABLE_ENTITY) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /** Asks the service to reload the catalogue (new levels, new books). Failures are logged, not thrown. */
    public void rebuildIndexQuietly() {
        try {
            call(() -> http.post().uri("/index/rebuild").retrieve().toBodilessEntity());
        } catch (ApiException e) {
            log.warn("ML index rebuild failed: {}", e.getMessage());
        }
    }

    private <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (ResourceAccessException e) {
            log.warn("ML service unreachable: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RECOMMENDER_UNAVAILABLE",
                    "Our recommendation cat is napping. Please try again in a moment.");
        } catch (HttpClientErrorException.UnprocessableEntity e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_USABLE_TEXT", "Not enough text to judge this book.");
        } catch (HttpClientErrorException.NotFound e) {
            throw ApiException.notFound("Book");
        } catch (RestClientResponseException e) {
            log.error("ML service error {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
            HttpStatus status = e.getStatusCode().value() == 503 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
            throw new ApiException(status, "RECOMMENDER_ERROR",
                    "The recommendation engine had a problem. Please try again in a moment.");
        }
    }
}
