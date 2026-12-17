package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Стори задана на уровне класса: метод без своей стори должен её унаследовать,
 * а метод со своей — переопределить.
 */
@Tag("scanner")
@Tag("class-story")
@Epic("Сканер: стори класса")
@Feature("Фича со стори класса")
@Story("Стори класса")
public class ClassLevelStoryTest {

    @Test
    @DisplayName("Метод наследует стори класса")
    void inheritsClassStory() {
        FakeSteps.run("Метод наследует стори класса");
        assertTrue(true);
    }

    @Test
    @Tag("regress")
    @Story("Стори метода")
    @DisplayName("Метод переопределяет стори класса")
    void overridesClassStory() {
        FakeSteps.run("Метод переопределяет стори класса");
        assertTrue(true);
    }
}
