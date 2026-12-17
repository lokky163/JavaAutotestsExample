package driver;

import core.config.AppConfig;
import io.qameta.allure.model.Status;
import io.qameta.allure.model.StatusDetails;
import io.qameta.allure.model.TestResult;
import io.qameta.allure.util.ResultsUtils;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public class TestDriverListener implements TestExecutionListener {
    private static final Logger LOG =
            Logger.getLogger(TestDriverListener.class.getName());
    private static final int TIMEOUT_MS = 5_000;

    private final RestAssuredConfig config;
    private final String baseUrl;
    private final String runId;
    private final String token;
    private final boolean enabled;
    private final TestResultReporter results;
    private final Set<String> reportedTests = ConcurrentHashMap.newKeySet();
    private TestPlan testPlan;

    public TestDriverListener() {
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
        this.results = new TestResultReporter();
        if (enabled) {
            post("/api/tests-driver/run", Map.of("test_run", runId));
        }
    }

    @Override
    public void testPlanExecutionStarted(TestPlan plan) {
        if (!enabled) {
            return;
        }
        this.testPlan = plan;
        post("/api/tests-driver/started", Map.of("test_run", runId));
        List<Map<String, String>> statuses = new ArrayList<>();
        for (String path : collectPaths(plan)) {
            statuses.add(statusBody(path, "Queued"));
        }
        sendStatuses(statuses);
    }

    @Override
    public void testPlanExecutionFinished(TestPlan plan) {
        if (!enabled) {
            return;
        }
        results.flush();
        post("/api/tests-driver/finished", Map.of("test_run", runId));
        TestAllureCollector.clear();
        results.stop();
    }

    @Override
    public void executionStarted(TestIdentifier identifier) {
        if (enabled && identifier.isTest()) {
            sendStatus(identifier, "Started");
        }
    }

    @Override
    public void executionFinished(
            TestIdentifier identifier,
            TestExecutionResult result) {
        if (!enabled) {
            return;
        }
        if (!identifier.isTest()) {
            result.getThrowable().ifPresent(throwable ->
                    saveContainerFailureResults(identifier, throwable));
            return;
        }
        String status = switch (result.getStatus()) {
            case SUCCESSFUL -> "Passed";
            case ABORTED -> "Skipped";
            case FAILED -> "Failed";
        };
        sendStatus(identifier, status);
        saveFinishedResult(identifier, result);
    }

    @Override
    public void executionSkipped(TestIdentifier identifier, String reason) {
        if (!enabled) {
            return;
        }
        if (identifier.isTest()) {
            sendStatus(identifier, "Skipped");
            saveSkippedResult(identifier, reason);
            return;
        }
        sendSkippedContainerStatuses(identifier);
        saveSkippedContainerResults(identifier, reason);
    }

    private void sendSkippedContainerStatuses(TestIdentifier container) {
        if (hasMethodSource(container)) {
            sendStatus(container, "Skipped");
            return;
        }
        if (testPlan == null) {
            return;
        }
        Set<String> paths = new LinkedHashSet<>();
        for (TestIdentifier child : testPlan.getDescendants(container)) {
            if (hasMethodSource(child)) {
                String path = testPath(child);
                if (path != null) {
                    paths.add(path);
                }
            }
        }
        List<Map<String, String>> statuses = new ArrayList<>();
        for (String path : paths) {
            statuses.add(statusBody(path, "Skipped"));
        }
        sendStatuses(statuses);
    }

    private void saveFinishedResult(
            TestIdentifier identifier,
            TestExecutionResult executionResult) {
        String uniqueId = identifier.getUniqueId();
        reportedTests.add(uniqueId);
        try {
            TestResult result = TestAllureCollector.takeResult(uniqueId);
            if (result == null) {
                result = AllureResultFactory.synthetic(
                        identifier,
                        AllureResultFactory.statusOf(executionResult),
                        executionResult.getThrowable()
                                .map(AllureResultFactory::statusDetails)
                                .orElse(null));
            } else {
                result = AllureResultFactory.finalizeResult(
                        result,
                        executionResult);
            }
            if (result.getUuid() == null || result.getUuid().isBlank()) {
                result.setUuid(UUID.randomUUID().toString());
            }
            results.queue(result);
        } catch (Throwable e) {
            LOG.log(Level.SEVERE,
                    "Failed to collect a result for " + uniqueId,
                    e);
        }
    }

    private void saveSkippedResult(
            TestIdentifier identifier,
            String reason) {
        if (!isResultCandidate(identifier)) {
            return;
        }
        saveSyntheticResult(identifier, Status.SKIPPED, skippedDetails(reason));
    }

    private void saveSkippedContainerResults(
            TestIdentifier container,
            String reason) {
        var details = skippedDetails(reason);
        var descendants = resultDescendants(container);
        if (descendants.isEmpty()) {
            if (hasMethodSource(container)) {
                saveSyntheticResult(container, Status.SKIPPED, details);
            }
            return;
        }
        descendants.forEach(child ->
                saveSyntheticResult(child, Status.SKIPPED, details));
    }

    private void saveContainerFailureResults(
            TestIdentifier container,
            Throwable throwable) {
        var status = ResultsUtils.getStatus(throwable).orElse(Status.BROKEN);
        var details = AllureResultFactory.statusDetails(throwable);
        var descendants = resultDescendants(container);
        boolean saved = false;
        for (TestIdentifier child : descendants) {
            if (reportedTests.contains(child.getUniqueId())) {
                continue;
            }
            saved = saveSyntheticResult(child, status, details) || saved;
        }
        if (!saved && hasMethodSource(container)) {
            saveSyntheticResult(container, status, details);
        }
    }

    private boolean saveSyntheticResult(
            TestIdentifier identifier,
            Status status,
            StatusDetails statusDetails) {
        if (!results.isEnabled()) {
            return false;
        }
        if (!isResultCandidate(identifier)) {
            return false;
        }
        if (!reportedTests.add(identifier.getUniqueId())) {
            return false;
        }
        try {
            results.queue(AllureResultFactory.synthetic(
                    identifier,
                    status,
                    statusDetails));
            return true;
        } catch (Throwable e) {
            LOG.log(Level.SEVERE,
                    "Failed to build a result for " + identifier.getUniqueId(),
                    e);
            return false;
        }
    }

    private List<TestIdentifier> resultDescendants(TestIdentifier container) {
        if (testPlan == null) {
            return List.of();
        }
        return testPlan.getDescendants(container).stream()
                .filter(TestDriverListener::isResultCandidate)
                .toList();
    }

    private static StatusDetails skippedDetails(String reason) {
        return new StatusDetails().setMessage(reason);
    }

    private void sendStatus(TestIdentifier identifier, String status) {
        String path = testPath(identifier);
        if (path != null) {
            sendStatuses(List.of(statusBody(path, status)));
        }
    }

    private void sendStatuses(List<Map<String, String>> statuses) {
        if (!statuses.isEmpty()) {
            post("/api/tests-driver/statuses", statuses);
        }
    }

    private Map<String, String> statusBody(String path, String status) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("test_run", runId);
        body.put("test_path", path);
        body.put("status", status);
        return body;
    }

    private List<String> collectPaths(TestPlan plan) {
        Set<String> paths = new LinkedHashSet<>();
        for (TestIdentifier root : plan.getRoots()) {
            if (hasMethodSource(root)) {
                addPath(paths, root);
            }
            for (TestIdentifier child : plan.getDescendants(root)) {
                if (hasMethodSource(child)) {
                    addPath(paths, child);
                }
            }
        }
        return new ArrayList<>(paths);
    }

    private void addPath(Set<String> paths, TestIdentifier identifier) {
        String path = testPath(identifier);
        if (path != null) {
            paths.add(path);
        }
    }

    private static String testPath(TestIdentifier identifier) {
        return identifier.getSource()
                .filter(MethodSource.class::isInstance)
                .map(MethodSource.class::cast)
                .map(source -> source.getClassName() + "#" + source.getMethodName())
                .orElse(null);
    }

    private static boolean hasMethodSource(TestIdentifier identifier) {
        return identifier.getSource()
                .filter(MethodSource.class::isInstance)
                .isPresent();
    }

    private static boolean isResultCandidate(TestIdentifier identifier) {
        return hasMethodSource(identifier);
    }

    private void post(String path, Object body) {
        try {
            Response response = RestAssured.given()
                    .config(config)
                    .baseUri(baseUrl)
                    .header("Authorization", "Bearer " + token)
                    .contentType(ContentType.JSON)
                    .body(body)
                    .post(path);
            if (response.statusCode() != 200) {
                LOG.log(
                        Level.WARNING,
                        "Driver request {0} rejected: {1} {2}",
                        new Object[] {
                                path,
                                response.statusCode(),
                                response.asString(),
                        });
            }
        } catch (Throwable error) {
            LOG.log(Level.WARNING, "Driver request " + path + " failed", error);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
