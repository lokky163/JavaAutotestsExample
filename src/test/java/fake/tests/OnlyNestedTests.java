package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Класс без собственных тестов: только {@code @Nested}-класс.
 * Проверяем, что сканер не падает на внешнем классе без тестовых методов.
 */
@Tag("scanner")
@Tag("nested")
@Epic("Сканер: только вложенные")
@Feature("Фича только с вложенными тестами")
public class OnlyNestedTests {

    @Nested
    @DisplayName("Единственный вложенный класс")
    class OnlyNestedClass {

        @Test
        @Tag("smoke")
        @Story("Стори единственного вложенного класса")
        @DisplayName("Тест внутри единственного вложенного класса")
        void nestedOnlyTest() {
            FakeSteps.run("Тест внутри единственного вложенного класса");
            assertTrue(true);
        }
    }
}
