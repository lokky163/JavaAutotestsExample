package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

/**
 * Отключённые тесты разных видов: проверяем, что драйвер присылает
 * {@code Skipped} и для обычного теста, и для контейнеров, которые JUnit
 * пропускает целиком.
 */
@Tag("scanner")
@Tag("disabled")
@Epic("Сканер: отключённые тесты")
@Feature("Пропуск отдельных тестов")
public class DisabledTests {

    @Test
    @Disabled("plain test is disabled")
    @DisplayName("Отключённый обычный тест")
    void disabledPlainTest() {
    }

    @ParameterizedTest
    @Disabled("parameterized test is disabled")
    @ValueSource(ints = {1, 2})
    @DisplayName("Отключённый параметризованный тест")
    void disabledParameterizedTest(int value) {
    }

    @RepeatedTest(2)
    @Disabled("repeated test is disabled")
    @DisplayName("Отключённый повторяемый тест")
    void disabledRepeatedTest() {
    }

    @TestFactory
    @Disabled("test factory is disabled")
    @DisplayName("Отключённая фабрика тестов")
    Stream<DynamicTest> disabledFactoryTest() {
        return Stream.of(DynamicTest.dynamicTest("dynamic", () -> {
        }));
    }

    @Nested
    @Disabled("nested class is disabled")
    @DisplayName("Отключённый вложенный класс")
    class DisabledNested {

        @Test
        @DisplayName("Тест внутри отключённого вложенного класса")
        void nestedTest() {
        }
    }
}
