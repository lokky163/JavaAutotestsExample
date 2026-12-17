package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.*;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Обычный внешний класс с вложенными классами.
 *
 * <p>Проверяем, что сканер обходит {@code @Nested}-классы и корректно
 * наследует/переопределяет эпик, фичу и стори.</p>
 */
@Tag("scanner")
@Tag("nested")
@Epic("Сканер: вложенные классы")
@Feature("Внешняя фича")
public class NestedTests {

    @Test
    @Tag("smoke")
    @Story("Тест внешнего класса")
    @DisplayName("Обычный тест внешнего класса")
    void outerTest() {
        FakeSteps.run("Обычный тест внешнего класса");
        assertTrue(true);
    }

    @Nested
    @DisplayName("Вложенный класс без своих эпика и фичи")
    class NestedWithoutOwnEpicAndFeature {

        @Test
        @Story("Стори вложенного класса")
        @DisplayName("Вложенный тест наследует эпик и фичу внешнего класса")
        void nestedInheritsOuterMetadata() {
            FakeSteps.run("Вложенный тест наследует эпик и фичу внешнего класса");
            assertTrue(true);
        }
    }

    @Nested
    @DisplayName("Вложенный класс без аннотаций")
    class NestedWithoutAnnotations {

        @Test
        @DisplayName("Вложенный тест без стори")
        void nestedWithoutStory() {
            FakeSteps.run("Вложенный тест без стори");
            assertTrue(true);
        }
    }

    @Nested
    @Epic("Сканер: вложенный эпик")
    @Feature("Фича вложенного класса")
    @DisplayName("Вложенный класс со своими эпиком и фичей")
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class NestedWithOwnEpicAndFeature {

        @Test
        @Order(1)
        @Tag("regress")
        @Story("Стори вложенного эпика")
        @DisplayName("Вложенный тест со своим эпиком и фичей")
        void nestedWithOwnMetadata() {
            FakeSteps.run("Вложенный тест со своим эпиком и фичей");
            assertTrue(true);
        }

        @Test
        @Order(2)
        @DisplayName("Второй вложенный тест без стори")
        void nestedWithoutStory() {
            FakeSteps.run("Второй вложенный тест без стори");
            assertTrue(true);
        }

        @Nested
        @DisplayName("Вложенный класс второго уровня")
        class SecondLevelNested {

            @Test
            @Tag("nested-level-2")
            @DisplayName("Тест второго уровня наследует эпик и фичу первого уровня")
            void secondLevelTest() {
                FakeSteps.run("Тест второго уровня наследует эпик и фичу первого уровня");
                assertTrue(true);
            }
        }
    }
}
