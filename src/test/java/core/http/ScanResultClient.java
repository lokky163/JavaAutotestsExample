package core.http;

import core.config.AppConfig;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ScanResultClient {
    private static final int TIMEOUT_MS = 5_000;
    private static final int RESULT_TIMEOUT_MS = 60_000;
    private static final String RESULT_PATH = "/api/v1/internal/scans/%s/results";

    private final RestAssuredConfig resultConfig;
    private final String baseUrl;
    private final String scanId;
    private final String token;

    public ScanResultClient() {
        this.resultConfig = RestAssuredConfig.config().httpClient(
                HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", TIMEOUT_MS)
                        .setParam("http.socket.timeout", RESULT_TIMEOUT_MS));
        var config = AppConfig.get();
        this.baseUrl = config.get("tr.url");
        this.scanId = config.get("tr.scan.id");
        this.token = config.get("tr.scan.token");
    }

    public boolean isEnabled() {
        return !blank(baseUrl) && !blank(scanId) && !blank(token);
    }

    public void sendResult(
            String target,
            Map<String, Object> tree,
            List<String> tags) {
        if (!isEnabled()) {
            throw new IllegalStateException(
                    "Scan result delivery is not configured");
        }
        var body = new LinkedHashMap<String, Object>();
        body.put("target", target);
        body.put("tree", tree);
        body.put("tags", tags);
        Response response = RestAssured.given()
                .config(resultConfig)
                .baseUri(baseUrl)
                .header("Authorization", "Bearer " + token)
                .contentType(ContentType.JSON)
                .body(body)
                .post(RESULT_PATH.formatted(scanId));
        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "Scan result for target '%s' was rejected: %s %s"
                            .formatted(
                                    target,
                                    response.statusCode(),
                                    response.asString()));
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
