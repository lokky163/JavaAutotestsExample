package driver;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import core.config.AppConfig;
import io.qameta.allure.model.Allure2ModelJackson;
import io.qameta.allure.model.Attachment;
import io.qameta.allure.model.StepResult;
import io.qameta.allure.model.TestResult;
import io.restassured.RestAssured;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Отправляет Allure-совместимые результаты тестов и их вложения в TMS.
 */
public class TestResultReporter {
    private static final Logger LOG =
            Logger.getLogger(TestResultReporter.class.getName());
    private static final String TOKEN_HEADER = "Authorization";
    private static final int TIMEOUT_MS = 5_000;
    private static final int UPLOAD_TIMEOUT_MS = 60_000;
    private static final int FLUSH_INTERVAL_SEC = 5;
    private static final int MAX_BATCH_SIZE = 25;
    private static final Path ALLURE_PATH = Paths.get(
            System.getProperty("allure.results.directory", "target/allure-results"));
    private static final TypeReference<Map<String, Object>> RESULT_MAP =
            new TypeReference<>() { };

    private final RestAssuredConfig config;
    private final RestAssuredConfig uploadConfig;
    private final ObjectMapper allureMapper = Allure2ModelJackson.createMapper();
    private final Queue<Map<String, Object>> resultQueue = new ConcurrentLinkedQueue<>();
    private final Set<String> uploadedAttachments = ConcurrentHashMap.newKeySet();
    private final String baseUrl;
    private final String runId;
    private final String token;
    private final boolean enabled;
    private final ScheduledExecutorService scheduler;

    public TestResultReporter() {
        this.config = RestAssuredConfig.config().httpClient(
                HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", TIMEOUT_MS)
                        .setParam("http.socket.timeout", TIMEOUT_MS));
        this.uploadConfig = RestAssuredConfig.config().httpClient(
                HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", TIMEOUT_MS)
                        .setParam("http.socket.timeout", UPLOAD_TIMEOUT_MS));
        var appConfig = AppConfig.get();
        this.baseUrl = appConfig.get("tr.url");
        this.runId = appConfig.get("tr.run.id");
        this.token = appConfig.get("tr.run.token");
        this.enabled = !appConfig.flag("tr.scan.enabled")
                && !blank(baseUrl)
                && !blank(runId)
                && !blank(token);
        if (enabled) {
            this.scheduler = Executors.newSingleThreadScheduledExecutor(
                    TestResultReporter::daemonThread);
            this.scheduler.scheduleAtFixedRate(
                    this::flush,
                    FLUSH_INTERVAL_SEC,
                    FLUSH_INTERVAL_SEC,
                    TimeUnit.SECONDS);
        } else {
            this.scheduler = null;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void queue(TestResult result) {
        if (!enabled) {
            return;
        }
        uploadAttachments(result);
        resultQueue.add(allureMapper.convertValue(result, RESULT_MAP));
    }

    public synchronized void flush() {
        if (!enabled || resultQueue.isEmpty()) {
            return;
        }
        List<Map<String, Object>> batch = new ArrayList<>();
        Map<String, Object> item;
        while ((item = resultQueue.poll()) != null) {
            batch.add(item);
        }
        if (batch.isEmpty()) {
            return;
        }
        List<Map<String, Object>> failed = new ArrayList<>();
        for (int start = 0; start < batch.size(); start += MAX_BATCH_SIZE) {
            int end = Math.min(start + MAX_BATCH_SIZE, batch.size());
            List<Map<String, Object>> chunk = batch.subList(start, end);
            if (!sendResults(chunk)) {
                failed.addAll(chunk);
            }
        }
        if (!failed.isEmpty()) {
            failed.forEach(resultQueue::add);
            LOG.log(Level.SEVERE,
                    "Test results are kept for the next flush: {0}",
                    failed.size());
        }
    }

    public void stop() {
        if (scheduler == null) {
            return;
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                LOG.warning("Result flush scheduler did not stop in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void uploadAttachments(TestResult result) {
        List<Attachment> attachments = new ArrayList<>(result.getAttachments());
        collectAttachments(result.getSteps(), attachments);
        attachments.forEach(this::uploadAttachment);
    }

    private static void collectAttachments(
            List<StepResult> steps,
            List<Attachment> target) {
        if (steps == null) {
            return;
        }
        for (StepResult step : steps) {
            target.addAll(step.getAttachments());
            collectAttachments(step.getSteps(), target);
        }
    }

    private void uploadAttachment(Attachment attachment) {
        String source = attachment.getSource();
        if (source == null || source.isBlank()
                || !uploadedAttachments.add(source)) {
            return;
        }
        Path fileName = Paths.get(source).getFileName();
        Path file = fileName == null ? ALLURE_PATH : ALLURE_PATH.resolve(fileName);
        if (fileName == null || !Files.isRegularFile(file)) {
            LOG.log(Level.WARNING,
                    "Attachment file not found: {0}", file);
            uploadedAttachments.remove(source);
            return;
        }
        if (!sendAttachment(file, source, attachment.getType())) {
            uploadedAttachments.remove(source);
            LOG.log(Level.WARNING,
                    "Attachment will be retried on the next flush: {0}", source);
        }
    }

    private boolean sendAttachment(
            Path file,
            String fileName,
            String contentType) {
        try {
            byte[] content = Files.readAllBytes(file);
            String mimeType = blank(contentType)
                    ? ContentType.BINARY.getAcceptHeader()
                    : contentType;
            Response response = RestAssured.given()
                    .config(uploadConfig)
                    .baseUri(baseUrl)
                    .header(TOKEN_HEADER, "Bearer " + token)
                    .queryParam("test_run", runId)
                    .multiPart("file", fileName, content, mimeType)
                    .post("/api/tests-driver/attachments");
            if (response.statusCode() != 200) {
                LOG.log(Level.SEVERE,
                        "Attachment {0} rejected: {1} {2}",
                        new Object[] {
                                fileName,
                                response.statusCode(),
                                response.asString(),
                        });
                return false;
            }
            return true;
        } catch (Throwable e) {
            LOG.log(Level.SEVERE,
                    "Attachment " + fileName + " not sent",
                    e);
            return false;
        }
    }

    private boolean sendResults(List<Map<String, Object>> results) {
        if (results.isEmpty()) {
            return true;
        }
        var body = new LinkedHashMap<String, Object>();
        body.put("test_run", runId);
        body.put("results", results);
        try {
            Response response = RestAssured.given()
                    .config(uploadConfig)
                    .baseUri(baseUrl)
                    .header(TOKEN_HEADER, "Bearer " + token)
                    .contentType(ContentType.JSON)
                    .body(body)
                    .post("/api/tests-driver/results");
            if (response.statusCode() != 200) {
                LOG.log(Level.SEVERE,
                        "Results batch of {0} rejected: {1} {2}",
                        new Object[] {
                                results.size(),
                                response.statusCode(),
                                response.asString(),
                        });
                return false;
            }
            LOG.log(Level.INFO,
                    "Results batch of {0} accepted by server",
                    results.size());
            return true;
        } catch (Throwable e) {
            LOG.log(Level.SEVERE,
                    "Results batch of " + results.size() + " not sent",
                    e);
            return false;
        }
    }

    private static Thread daemonThread(Runnable runnable) {
        var thread = new Thread(runnable, "tr-results-flush");
        thread.setDaemon(true);
        return thread;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
