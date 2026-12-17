package driver;

import io.qameta.allure.Allure;
import io.qameta.allure.model.TestResult;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Сохраняет Allure-результат теста до того, как Allure-слушатель закроет
 * тест-кейс. После закрытия {@code updateTestCase} уже ничего не возвращает,
 * поэтому шаги, вложения и ссылки нужно забрать в {@code afterEach}.
 */
public class TestAllureCollector implements AfterEachCallback {
    private static final Map<String, TestResult> RESULTS =
            new ConcurrentHashMap<>();

    @Override
    public void afterEach(ExtensionContext context) {
        var current = new AtomicReference<TestResult>();
        Allure.getLifecycle().updateTestCase(current::set);
        var testResult = current.get();
        if (testResult == null) {
            return;
        }
        RESULTS.put(context.getUniqueId(), testResult);
    }

    static TestResult takeResult(String uniqueId) {
        return RESULTS.remove(uniqueId);
    }

    static void clear() {
        RESULTS.clear();
    }
}
