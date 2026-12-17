package fake.tests;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Тестовый класс в конце цепочки наследования: собственный тег плюс теги
 * базы и промежуточного класса должны попасть в результаты сканера.
 */
@Tag("inherited-own")
public class InheritedTagsTest extends InheritedTagsMiddle {

    @Test
    @DisplayName("Тест наследует теги всей иерархии классов")
    void inheritsTagsFromClassHierarchy() {
        FakeSteps.run("Тест наследует теги всей иерархии классов");
        assertTrue(true);
    }
}
