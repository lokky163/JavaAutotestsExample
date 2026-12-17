package fake.tests;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.Tag;

/**
 * Верхний класс иерархии: теги и Allure-аннотации заданы только здесь.
 *
 * <p>Сканер обязан видеть их у тестов наследников, несмотря на промежуточный
 * класс между базой и тестовым классом.</p>
 */
@Tag("inherited-base")
@Epic("Сканер: наследование тегов")
@Feature("Теги через два уровня наследования")
public abstract class InheritedTagsBase {
}
