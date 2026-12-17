package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Класс без фичи: сканер должен использовать "No feature".
 */
@Tag("scanner")
@Tag("no-feature")
@Epic("Сканер: только эпик")
public class NoFeatureTest {

    @Test
    @Tag("regress")
    @Story("Стори без фичи")
    @DisplayName("Тест без фичи, но со стори")
    void withoutFeature() {
        FakeSteps.run("Тест без фичи, но со стори");
        assertTrue(true);
    }

    // @Test
    // @DisplayName("Тест без фичи и без стори")
    // void withoutFeatureAndStory() {
    //     FakeSteps.run("Тест без фичи и без стори");
    //     assertTrue(true);
    // }
}
