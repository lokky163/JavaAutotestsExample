package driver;

import io.qameta.allure.Description;
import io.qameta.allure.model.Label;
import io.qameta.allure.model.Link;
import io.qameta.allure.model.Stage;
import io.qameta.allure.model.Status;
import io.qameta.allure.model.StatusDetails;
import io.qameta.allure.model.TestResult;
import io.qameta.allure.util.AnnotationUtils;
import io.qameta.allure.util.ResultsUtils;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.TestTag;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestIdentifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Дополняет снимок Allure-результата полями, которые Allure заполняет только
 * при остановке теста, и собирает результат для теста, который Allure не начал.
 */
public final class AllureResultFactory {
    private AllureResultFactory() {
    }

    public static TestResult finalizeResult(
            TestResult result,
            TestExecutionResult executionResult) {
        if (result.getStage() == null) {
            result.setStage(Stage.FINISHED);
        }
        if (result.getStop() == null) {
            result.setStop(System.currentTimeMillis());
        }
        if (result.getStatus() == null) {
            result.setStatus(statusOf(executionResult));
        }
        if (result.getStatusDetails() == null) {
            executionResult.getThrowable()
                    .flatMap(ResultsUtils::getStatusDetails)
                    .ifPresent(result::setStatusDetails);
        }
        return result;
    }

    public static TestResult synthetic(
            TestIdentifier testIdentifier,
            Status status,
            StatusDetails statusDetails) {
        MethodSource source = methodSource(testIdentifier);
        long now = System.currentTimeMillis();
        var result = new TestResult()
                .setUuid(UUID.randomUUID().toString())
                .setName(testIdentifier.getDisplayName())
                .setStatus(status)
                .setStatusDetails(statusDetails)
                .setStage(Stage.FINISHED)
                .setStart(now)
                .setStop(now)
                .setHistoryId(ResultsUtils.md5(testIdentifier.getUniqueId()));
        if (source != null) {
            result.setFullName("%s.%s".formatted(
                    source.getClassName(),
                    source.getMethodName()));
        }
        result.setLabels(labels(testIdentifier, source));
        result.setLinks(links(source));
        addDescription(result, source);
        return result;
    }

    public static Status statusOf(TestExecutionResult executionResult) {
        return switch (executionResult.getStatus()) {
            case SUCCESSFUL -> Status.PASSED;
            case ABORTED -> Status.SKIPPED;
            case FAILED -> executionResult.getThrowable()
                    .flatMap(ResultsUtils::getStatus)
                    .orElse(Status.BROKEN);
        };
    }

    public static StatusDetails statusDetails(Throwable throwable) {
        if (throwable == null) {
            return null;
        }
        return ResultsUtils.getStatusDetails(throwable)
                .orElseGet(() -> new StatusDetails().setMessage(throwable.toString()));
    }

    private static MethodSource methodSource(TestIdentifier testIdentifier) {
        return testIdentifier.getSource()
                .filter(MethodSource.class::isInstance)
                .map(MethodSource.class::cast)
                .orElse(null);
    }

    private static List<Label> labels(
            TestIdentifier testIdentifier,
            MethodSource source) {
        List<Label> labels = new ArrayList<>();
        testIdentifier.getTags().stream()
                .map(TestTag::getName)
                .map(ResultsUtils::createTagLabel)
                .forEach(labels::add);
        labels.addAll(ResultsUtils.getProvidedLabels());
        if (source != null) {
            labels.add(ResultsUtils.createPackageLabel(source.getClassName()));
            labels.add(ResultsUtils.createTestClassLabel(source.getClassName()));
            labels.add(ResultsUtils.createTestMethodLabel(source.getMethodName()));
            labels.addAll(AnnotationUtils.getLabels(source.getJavaClass()));
            labels.addAll(AnnotationUtils.getLabels(source.getJavaMethod()));
        }
        labels.add(ResultsUtils.createHostLabel());
        labels.add(ResultsUtils.createThreadLabel());
        labels.add(ResultsUtils.createFrameworkLabel("junit-platform"));
        labels.add(ResultsUtils.createLanguageLabel("java"));
        return labels;
    }

    private static List<Link> links(MethodSource source) {
        List<Link> links = new ArrayList<>();
        if (source == null) {
            return links;
        }
        links.addAll(AnnotationUtils.getLinks(source.getJavaClass()));
        links.addAll(AnnotationUtils.getLinks(source.getJavaMethod()));
        return links;
    }

    private static void addDescription(TestResult result, MethodSource source) {
        if (source == null) {
            return;
        }
        AnnotationSupport.findAnnotation(source.getJavaMethod(), Description.class)
                .map(Description::value)
                .ifPresent(result::setDescription);
    }
}
