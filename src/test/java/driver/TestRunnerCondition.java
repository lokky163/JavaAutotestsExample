package driver;

import core.config.AppConfig;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class TestRunnerCondition implements ExecutionCondition {
    private static final Logger LOG =
            Logger.getLogger(TestRunnerCondition.class.getName());
    private static final int TIMEOUT_MS = 5_000;
    private static final String TOKEN_HEADER = "Authorization";

    private final RestAssuredConfig config;
    private final String baseUrl;
    private final String runId;
    private final String token;
    private final boolean enabled;

    public TestRunnerCondition() {
        this.config = RestAssuredConfig.config().httpClient(
                HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", TIMEOUT_MS)
                        .setParam("http.socket.timeout", TIMEOUT_MS));
        var appConfig = AppConfig.get();
        this.baseUrl = appConfig.get("tr.url");
        this.runId = appConfig.get("tr.run.id");
        this.token = appConfig.get("tr.run.token");
        this.enabled = !appConfig.flag("tr.scan.enabled")
                && !blank(baseUrl)
                && !blank(runId)
                && !blank(token);
        LOG.info("[TR/condition] cancellation check enabled: " + enabled);
    }

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(
            ExtensionContext context) {
        if (!enabled) {
            return ConditionEvaluationResult.enabled(
                    "Cancellation check is disabled");
        }
        if (context.getTestMethod().isEmpty()) {
            return ConditionEvaluationResult.enabled("Applies to methods only");
        }
        String testPath = "%s#%s".formatted(
                context.getRequiredTestClass().getName(),
                context.getRequiredTestMethod().getName());
        try {
            if (!isTestCanceled(testPath)) {
                return ConditionEvaluationResult.enabled(
                        "Test is allowed to run");
            }
            LOG.warning("[TR/condition] test " + testPath
                    + " was canceled by the user");
            notifyCanceled(testPath);
            return ConditionEvaluationResult.disabled(
                    "Test execution was canceled");
        } catch (Throwable e) {
            LOG.log(Level.WARNING,
                    "[TR/condition] cancel check failed for " + testPath,
                    e);
            return ConditionEvaluationResult.enabled(
                    "Cancel check failed, test is allowed to run");
        }
    }

    private boolean isTestCanceled(String testPath) {
        Response response = RestAssured.given()
                .config(config)
                .baseUri(baseUrl)
                .header(TOKEN_HEADER, "Bearer " + token)
                .queryParam("test_run", runId)
                .queryParam("test_path", testPath)
                .get("/api/tests-driver/canceled");
        if (response.statusCode() != 200) {
            LOG.warning("[TR/condition] cancel check for " + testPath
                    + " rejected: " + response.statusCode()
                    + " " + response.asString());
            return false;
        }
        return Boolean.TRUE.equals(
                response.jsonPath().getBoolean("canceled"));
    }

    private void notifyCanceled(String testPath) {
        Map<String, String> status = new LinkedHashMap<>();
        status.put("test_run", runId);
        status.put("test_path", testPath);
        status.put("status", "Canceled");
        try {
            Response response = RestAssured.given()
                    .config(config)
                    .baseUri(baseUrl)
                    .header(TOKEN_HEADER, "Bearer " + token)
                    .contentType(ContentType.JSON)
                    .body(List.of(status))
                    .post("/api/tests-driver/statuses");
            if (response.statusCode() != 200) {
                LOG.warning("[TR/condition] Canceled status for " + testPath
                        + " rejected: " + response.statusCode()
                        + " " + response.asString());
            }
        } catch (Throwable e) {
            LOG.log(Level.WARNING,
                    "[TR/condition] Canceled status for " + testPath
                            + " not sent",
                    e);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
