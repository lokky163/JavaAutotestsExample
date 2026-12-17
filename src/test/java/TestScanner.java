import core.config.AppConfig;
import core.http.ScanResultClient;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.annotation.Testable;
import org.junit.platform.commons.support.AnnotationSupport;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Tag("scanner")
public class TestScanner {
    private static final String DEFAULT_EPIC = "No epic";
    private static final String DEFAULT_FEATURE = "No feature";
    private static final String DEFAULT_STORY = "No story";
    private static final Path TEST_CLASSES = Paths.get(
            "target/test-classes").toAbsolutePath().normalize();
    private static final Path SOURCE_ROOT = resolveSourceRoot(TEST_CLASSES);

    @Test
    public void parseTests() {
        ScanResultClient client = new ScanResultClient();
        if (!client.isEnabled()) {
            throw new IllegalStateException(
                    "Scan result delivery is not configured: "
                            + "check tr.url, tr.scan.id and tr.scan.token");
        }
        for (String targetPackage : readPackages()) {
            Map<String, Object> tree = scanPackage(targetPackage);
            List<String> tags = collectTags(tree);
            client.sendResult(targetPackage, tree, tags);
            System.out.println(
                    "Scan result for '%s' sent: %s tags"
                            .formatted(targetPackage, tags.size()));
        }
    }

    private static List<String> readPackages() {
        String raw = AppConfig.get().get("tr.scan.packages", "fake.tests");
        List<String> packages = new ArrayList<>();
        for (String part : raw.split("[,;]")) {
            String normalized = normalizePackage(part);
            if (!normalized.isBlank() && !packages.contains(normalized)) {
                packages.add(normalized);
            }
        }
        if (packages.isEmpty()) {
            packages.add("fake.tests");
        }
        return packages;
    }

    private static String normalizePackage(String raw) {
        String normalized = raw.trim().replace('\\', '/').replace('/', '.');
        while (normalized.startsWith(".")) {
            normalized = normalized.substring(1);
        }
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static Path resolveSourceRoot(Path testClasses) {
        Path projectRoot = testClasses.getParent();
        if (projectRoot != null) {
            projectRoot = projectRoot.getParent();
        }
        Path sourceRoot = projectRoot == null
                ? Paths.get("src/test/java")
                : projectRoot.resolve("src/test/java");
        return sourceRoot.toAbsolutePath().normalize();
    }

    private static Map<String, Object> scanPackage(String targetPackage) {
        Map<String, Object> tree = new LinkedHashMap<>();
        List<String> epics = new ArrayList<>();
        tree.put("epics", epics);
        Path packageRoot = TEST_CLASSES.resolve(
                targetPackage.replace('.', '/'));
        if (!Files.exists(packageRoot)) {
            return tree;
        }
        try (Stream<Path> walk = Files.walk(packageRoot)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".class"))
                    .sorted()
                    .forEach(path -> processClassFile(
                            path, packageRoot, tree, epics));
        } catch (IOException error) {
            System.err.println(
                    "Failed to scan package " + targetPackage + ": " + error);
        }
        return tree;
    }

    private static void processClassFile(
            Path classPath,
            Path packageRoot,
            Map<String, Object> tree,
            List<String> epics) {
        String className = TEST_CLASSES.relativize(classPath)
                .toString()
                .replace(File.separatorChar, '.');
        className = className.substring(0, className.length() - 6);
        try {
            Class<?> clazz = Class.forName(
                    className,
                    false,
                    Thread.currentThread().getContextClassLoader());
            TestMethodLocator.ClassSourceInfo sourceInfo =
                    TestMethodLocator.read(classPath);
            String sourceFile = sourceInfo.sourceFile().isBlank()
                    ? fallbackSourceFileName(clazz)
                    : sourceInfo.sourceFile();
            String file = relativeSourceFile(
                    packageRoot, classPath, sourceFile);
            Path sourcePath = SOURCE_ROOT.resolve(
                    clazz.getPackageName().replace('.', '/'))
                    .resolve(sourceFile);
            for (Method method : clazz.getDeclaredMethods()) {
                if (!AnnotationSupport.findAnnotation(method, Testable.class)
                        .isPresent()) {
                    continue;
                }
                Integer bodyLine = sourceInfo.bodyLine(
                        method.getName(),
                        TestMethodLocator.descriptor(method));
                Integer line = bodyLine == null
                        ? null
                        : TestMethodLocator.declarationLine(
                                sourcePath,
                                method.getName(),
                                bodyLine);
                addTest(
                        tree,
                        epics,
                        annotationValue(
                                method,
                                clazz,
                                Epic.class,
                                DEFAULT_EPIC),
                        annotationValue(
                                method,
                                clazz,
                                Feature.class,
                                DEFAULT_FEATURE),
                        annotationValue(
                                method,
                                clazz,
                                Story.class,
                                DEFAULT_STORY),
                        displayName(method),
                        className + "#" + method.getName(),
                        tags(method, clazz),
                        file,
                        line);
            }
        } catch (ClassNotFoundException | NoClassDefFoundError ignored) {
            System.err.println("Failed to load test class " + className);
        }
    }

    private static String fallbackSourceFileName(Class<?> clazz) {
        Class<?> topLevel = clazz;
        while (topLevel.getEnclosingClass() != null) {
            topLevel = topLevel.getEnclosingClass();
        }
        String simpleName = topLevel.getSimpleName();
        if (simpleName.isEmpty()) {
            String name = topLevel.getName();
            simpleName = name.substring(name.lastIndexOf('.') + 1);
        }
        return simpleName + ".java";
    }

    private static String relativeSourceFile(
            Path packageRoot,
            Path classPath,
            String sourceFile) {
        String relativeClass = packageRoot.relativize(classPath)
                .toString()
                .replace(File.separatorChar, '/');
        int slash = relativeClass.lastIndexOf('/');
        return slash < 0
                ? sourceFile
                : relativeClass.substring(0, slash + 1) + sourceFile;
    }

    @SuppressWarnings("unchecked")
    private static void addTest(
            Map<String, Object> tree,
            List<String> epics,
            String epic,
            String feature,
            String story,
            String name,
            String path,
            List<String> testTags,
            String file,
            Integer line) {
        if (!epics.contains(epic)) {
            epics.add(epic);
        }
        Map<String, Object> epicNode = (Map<String, Object>) tree.computeIfAbsent(
                epic,
                key -> new LinkedHashMap<String, Object>(Map.of(
                        "features", new ArrayList<String>())));
        List<String> features = (List<String>) epicNode.computeIfAbsent(
                "features",
                key -> new ArrayList<String>());
        if (!features.contains(feature)) {
            features.add(feature);
        }
        Map<String, Object> featureNode =
                (Map<String, Object>) epicNode.computeIfAbsent(
                        feature,
                        key -> new LinkedHashMap<String, Object>(Map.of(
                                "stories", new ArrayList<String>())));
        List<String> stories = (List<String>) featureNode.computeIfAbsent(
                "stories",
                key -> new ArrayList<String>());
        if (!stories.contains(story)) {
            stories.add(story);
        }
        List<Map<String, Object>> tests =
                (List<Map<String, Object>>) featureNode.computeIfAbsent(
                        story,
                        key -> new ArrayList<Map<String, Object>>());
        Map<String, Object> testInfo = new LinkedHashMap<>();
        testInfo.put("name", name);
        testInfo.put("path", path);
        testInfo.put("tags", testTags);
        if (file != null && !file.isBlank()) {
            testInfo.put("file", file);
        }
        if (line != null) {
            testInfo.put("line", line);
        }
        tests.add(testInfo);
    }

    private static String annotationValue(
            Method method,
            Class<?> clazz,
            Class<? extends Annotation> annotation,
            String fallback) {
        try {
            if (method.isAnnotationPresent(annotation)) {
                return annotationValue(method.getAnnotation(annotation),
                        annotation);
            }
            Class<?> current = clazz;
            while (current != null) {
                if (current.isAnnotationPresent(annotation)) {
                    return annotationValue(current.getAnnotation(annotation),
                            annotation);
                }
                current = current.getDeclaringClass();
            }
            current = clazz.getSuperclass();
            while (current != null && current != Object.class) {
                if (current.isAnnotationPresent(annotation)) {
                    return annotationValue(current.getAnnotation(annotation),
                            annotation);
                }
                current = current.getSuperclass();
            }
        } catch (Exception ignored) {
            return fallback;
        }
        return fallback;
    }

    private static String annotationValue(
            Annotation annotation,
            Class<? extends Annotation> annotationClass) throws Exception {
        return (String) annotationClass.getMethod("value")
                .invoke(annotation);
    }

    private static String displayName(Method method) {
        DisplayName displayName = method.getAnnotation(DisplayName.class);
        return displayName == null ? method.getName() : displayName.value();
    }

    private static List<String> tags(Method method, Class<?> clazz) {
        Set<String> result = new LinkedHashSet<>();
        addTags(result, method.getAnnotationsByType(Tag.class));
        Class<?> current = clazz;
        while (current != null) {
            addTags(result, current.getAnnotationsByType(Tag.class));
            current = current.getDeclaringClass();
        }
        current = clazz.getSuperclass();
        while (current != null && current != Object.class) {
            addTags(result, current.getAnnotationsByType(Tag.class));
            current = current.getSuperclass();
        }
        return new ArrayList<>(result);
    }

    private static void addTags(Set<String> target, Tag[] tags) {
        for (Tag tag : tags) {
            String value = tag.value().trim();
            if (!value.isEmpty()) {
                target.add(value);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> collectTags(Map<String, Object> tree) {
        Set<String> tags = new TreeSet<>();
        List<String> epics = (List<String>) tree.get("epics");
        for (String epic : epics) {
            Map<String, Object> epicNode = (Map<String, Object>) tree.get(epic);
            if (epicNode == null) {
                continue;
            }
            List<String> features = (List<String>) epicNode.get("features");
            for (String feature : features) {
                Map<String, Object> featureNode =
                        (Map<String, Object>) epicNode.get(feature);
                if (featureNode == null) {
                    continue;
                }
                List<String> stories =
                        (List<String>) featureNode.get("stories");
                for (String story : stories) {
                    List<Map<String, Object>> tests =
                            (List<Map<String, Object>>) featureNode.get(story);
                    if (tests == null) {
                        continue;
                    }
                    for (Map<String, Object> test : tests) {
                        Object values = test.get("tags");
                        if (values instanceof List<?> list) {
                            for (Object value : list) {
                                if (value instanceof String text) {
                                    tags.add(text);
                                }
                            }
                        }
                    }
                }
            }
        }
        return tags.stream().collect(Collectors.toList());
    }
}
