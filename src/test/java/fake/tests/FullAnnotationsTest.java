package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Обычный класс: эпик, фича и стори заданы, часть методов переопределяет
 * аннотации уровня класса, часть — нет.
 */
@Tag("scanner")
@Tag("full")
@Epic("Сканер: полный набор")
@Feature("Фича класса")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class FullAnnotationsTest {

    @Test
    @Order(1)
    @Tag("smoke")
    @Story("Стори метода")
    @DisplayName("Тест с полным набором аннотаций")
    void fullAnnotations() {
        FakeSteps.run("Тест с полным набором аннотаций");
        assertTrue(true);
    }

    @Test
    @Order(2)
    @Tag("regress")
    @Epic("Сканер: эпик метода")
    @Feature("Фича метода")
    @Story("Стори метода")
    @DisplayName("Метод переопределяет эпик и фичу")
    void methodOverridesEpicAndFeature() {
        FakeSteps.run("Метод переопределяет эпик и фичу");
        assertTrue(true);
    }

    @Test
    @Order(3)
    @DisplayName("Метод без Story")
    void methodWithoutStory() {
        FakeSteps.run("Метод без Story");
        assertTrue(true);
    }

    @Test
    @Order(4)
    void methodWithoutDisplayName() {
        FakeSteps.run("methodWithoutDisplayName");
        assertTrue(true);
    }
}
