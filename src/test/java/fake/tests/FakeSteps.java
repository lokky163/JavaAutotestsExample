package fake.tests;

import core.config.AppConfig;
import io.qameta.allure.Allure;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Фейковые шаги с задержками для проверки вложенности шагов в отчёте Allure.
 *
 * <p>Задержка по умолчанию — 1.5 секунды на один {@code sleep}, всего около
 * 13.5 секунды на тест. Для быстрого прогона задержку можно переопределить:
 * {@code -Dfake.step.delay.ms=100}.</p>
 *
 * <p>С вероятностью 10% тест падает на одном из случайных ожиданий. Вероятность
 * можно переопределить: {@code -Dfake.step.failure.probability=0} — отключить,
 * {@code =1} — падать всегда.</p>
 */
public final class FakeSteps {

    private static final long STEP_DELAY_MS = Long.parseLong(
            AppConfig.get().get("fake.step.delay.ms", "1500"));
    private static final double FAILURE_PROBABILITY = Double.parseDouble(
            AppConfig.get().get("fake.step.failure.probability", "0.1"));
    private static final int TOTAL_SLEEPS = 9;

    private FakeSteps() {
    }

    public static void run(String testName) {
        AtomicInteger sleepCounter = new AtomicInteger();
        int failAtSleep = ThreadLocalRandom.current().nextDouble() < FAILURE_PROBABILITY
                ? ThreadLocalRandom.current().nextInt(TOTAL_SLEEPS)
                : -1;

        Allure.step("Подготовка: " + testName, () -> {
            sleep(sleepCounter, failAtSleep);
            Allure.step("Подготовка данных", () -> {
                sleep(sleepCounter, failAtSleep);
                Allure.step("Проверка входных данных", () -> sleep(sleepCounter, failAtSleep));
            });
        });

        Allure.step("Выполнение: " + testName, () -> {
            sleep(sleepCounter, failAtSleep);
            Allure.step("Основное действие", () -> {
                sleep(sleepCounter, failAtSleep);
                Allure.step("Проверка результата действия", () -> sleep(sleepCounter, failAtSleep));
            });
        });

        Allure.step("Завершение: " + testName, () -> {
            sleep(sleepCounter, failAtSleep);
            Allure.step("Очистка данных", () -> {
                sleep(sleepCounter, failAtSleep);
                Allure.step("Финальная проверка", () -> sleep(sleepCounter, failAtSleep));
            });
        });
    }

    /**
     * Единственное место, где используется {@link Thread#sleep(long)}.
     * Прерывание не пробрасывается наружу, а корректно обрабатывается.
     *
     * <p>Если текущее ожидание выбрано для имитации падения, после задержки
     * выбрасывается {@link AssertionError}.</p>
     */
    private static void sleep(AtomicInteger sleepCounter, int failAtSleep) {
        int currentSleep = sleepCounter.getAndIncrement();

        try {
            Thread.sleep(STEP_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Фейковый шаг был прерван", e);
        }

        if (currentSleep == failAtSleep) {
            throw new AssertionError(
                    "Имитация падения на ожидании #%d (заданная вероятность %.0f%%)"
                            .formatted(currentSleep + 1, FAILURE_PROBABILITY * 100)
            );
        }
    }
}
