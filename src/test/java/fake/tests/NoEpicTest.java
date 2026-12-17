package fake.tests;

import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Класс без эпика: сканер должен положить тесты в "No epic".
 */
@Tag("scanner")
@Tag("no-epic")
@Feature("Фича без эпика")
public class NoEpicTest {

    @Test
    @Tag("smoke")
    @Story("Стори без эпика")
    @DisplayName("Тест без эпика, но со стори")
    void withoutEpic() {
        FakeSteps.run("Тест без эпика, но со стори");
        assertTrue(true);
    }

    @Test
    @DisplayName("Тест без эпика и без стори")
    void withoutEpicAndStory() {
        FakeSteps.run("Тест без эпика и без стори");
        assertTrue(true);
    }
}
