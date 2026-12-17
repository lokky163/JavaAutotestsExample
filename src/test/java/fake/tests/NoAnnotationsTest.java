package fake.tests;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Класс без Allure-аннотаций: сканер должен подставить все значения по умолчанию,
 * а именем теста — имя метода.
 */
@Tag("scanner")
@Tag("plain")
public class NoAnnotationsTest {

    @Test
    @Tag("regress")
    void plainTestWithoutAnnotations() {
        FakeSteps.run("plainTestWithoutAnnotations");
        assertTrue(true);
    }
}
