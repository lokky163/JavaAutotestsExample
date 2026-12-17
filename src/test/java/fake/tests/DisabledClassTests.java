package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Класс, отключённый целиком: JUnit присылает один пропуск контейнера,
 * а статусы должны уйти по каждому вложенному тесту.
 */
@Tag("scanner")
@Tag("disabled")
@Epic("Сканер: отключённые тесты")
@Feature("Пропуск всего класса")
@Disabled("whole class is disabled")
public class DisabledClassTests {

    @Test
    @DisplayName("Первый тест отключённого класса")
    void firstDisabledTest() {
    }

    @Test
    @DisplayName("Второй тест отключённого класса")
    void secondDisabledTest() {
    }
}
