package fake.tests;

import io.qameta.allure.Story;
import org.junit.jupiter.api.Tag;

/**
 * Промежуточный класс между базой с тегами и тестовым классом.
 */
@Tag("inherited-middle")
@Story("Стори из промежуточного класса")
public abstract class InheritedTagsMiddle extends InheritedTagsBase {
}
