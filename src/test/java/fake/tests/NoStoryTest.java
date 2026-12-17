package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Класс без стори: сканер должен использовать "No story".
 */
@Tag("scanner")
@Tag("no-story")
@Epic("Сканер: без стори")
@Feature("Фича без стори")
public class NoStoryTest {

    @Test
    @Tag("smoke")
    @Tag("Test_tag_updated")
    @DisplayName("Тест без стори")
    void withoutStory() {
        FakeSteps.run("Тест без стори");
        assertTrue(true);
    }

    @Test
    @DisplayName("Ещё один тест без стори")
    void anotherWithoutStory() {
        FakeSteps.run("Ещё один тест без стори");
        assertTrue(true);
    }
}
