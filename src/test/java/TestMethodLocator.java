import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Достаёт из class-файла имя исходника и строки тел методов, а затем уточняет
 * строку объявления метода по исходнику.
 *
 * <p>Номер из LineNumberTable указывает на первую инструкцию метода. Ссылка
 * в GitLab должна вести на объявление, поэтому сканер ищет его в исходнике
 * выше найденной строки: между объявлением и телом находятся только аннотации,
 * параметры и пробелы.</p>
 */
public final class TestMethodLocator {

    private static final int MAX_UPWARD_SEARCH = 40;

    private TestMethodLocator() {
    }

    public record ClassSourceInfo(String sourceFile, Map<String, Integer> methodBodyLines) {
        public Integer bodyLine(String methodName, String descriptor) {
            return methodBodyLines.get(methodName + descriptor);
        }
    }

    public static ClassSourceInfo read(Path classFile) {
        try {
            return parse(Files.readAllBytes(classFile));
        } catch (IOException | RuntimeException ignored) {
            return new ClassSourceInfo("", Map.of());
        }
    }

    public static String descriptor(Method method) {
        StringBuilder descriptor = new StringBuilder("(");
        for (Class<?> parameter : method.getParameterTypes()) {
            descriptor.append(typeDescriptor(parameter));
        }
        return descriptor.append(')').append(typeDescriptor(method.getReturnType())).toString();
    }

    private static String typeDescriptor(Class<?> type) {
        if (type.isArray()) {
            return "[" + typeDescriptor(type.getComponentType());
        }
        if (type == void.class) return "V";
        if (type == boolean.class) return "Z";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == float.class) return "F";
        if (type == double.class) return "D";
        return "L" + type.getName().replace('.', '/') + ";";
    }

    /**
     * Ищет строку объявления метода не выше строки первой инструкции.
     */
    public static Integer declarationLine(Path sourceFile, String methodName, int bodyLine) {
        if (!Files.isRegularFile(sourceFile)) {
            return bodyLine;
        }
        try {
            List<String> lines = Files.readAllLines(sourceFile, StandardCharsets.UTF_8);
            int last = Math.min(bodyLine, lines.size());
            int first = Math.max(1, last - MAX_UPWARD_SEARCH);
            for (int lineNumber = last; lineNumber >= first; lineNumber--) {
                if (looksLikeDeclaration(lines.get(lineNumber - 1), methodName)) {
                    return lineNumber;
                }
            }
        } catch (IOException ignored) {
            // Оставляем строку из class-файла: она всё равно внутри метода.
        }
        return bodyLine;
    }

    private static boolean looksLikeDeclaration(String line, String methodName) {
        String trimmed = line.trim();
        if (trimmed.isEmpty()
                || trimmed.startsWith("//")
                || trimmed.startsWith("*")
                || trimmed.startsWith("@")
                || trimmed.startsWith("return ")) {
            return false;
        }

        int searchFrom = 0;
        while (true) {
            int nameIndex = line.indexOf(methodName, searchFrom);
            if (nameIndex < 0) {
                return false;
            }
            int afterName = nameIndex + methodName.length();
            boolean nameBoundary = nameIndex == 0
                    || !Character.isJavaIdentifierPart(line.charAt(nameIndex - 1));
            boolean call = afterName < line.length() && line.charAt(afterName) == '(';
            if (nameBoundary && call && hasReturnTypeBefore(line, nameIndex)) {
                return true;
            }
            searchFrom = nameIndex + 1;
        }
    }

    private static boolean hasReturnTypeBefore(String line, int nameIndex) {
        int previous = nameIndex - 1;
        while (previous >= 0 && Character.isWhitespace(line.charAt(previous))) {
            previous--;
        }
        if (previous < 0) {
            return false;
        }
        char symbol = line.charAt(previous);
        return symbol != '.' && symbol != '=' && symbol != ',';
    }

    private static ClassSourceInfo parse(byte[] bytes) {
        Reader reader = new Reader(bytes);
        if (reader.u4() != 0xCAFEBABEL) {
            return new ClassSourceInfo("", Map.of());
        }

        reader.skip(4);
        int constantPoolCount = reader.u2();
        String[] utf8 = new String[constantPoolCount];
        for (int index = 1; index < constantPoolCount; index++) {
            int tag = reader.u1();
            switch (tag) {
                case 1 -> utf8[index] = reader.utf8();
                case 3, 4 -> reader.skip(4);
                case 5, 6 -> {
                    reader.skip(8);
                    index++;
                }
                case 7, 8, 16, 19, 20 -> reader.skip(2);
                case 9, 10, 11, 12, 17, 18 -> reader.skip(4);
                case 15 -> reader.skip(3);
                default -> throw new IllegalStateException("Unknown constant pool tag: " + tag);
            }
        }

        reader.skip(6);
        reader.skip(2L * reader.u2());
        skipMembers(reader);

        Map<String, Integer> methodBodyLines = new HashMap<>();
        int methodsCount = reader.u2();
        for (int methodIndex = 0; methodIndex < methodsCount; methodIndex++) {
            reader.skip(2);
            String methodName = utf8[reader.u2()];
            String methodDescriptor = utf8[reader.u2()];
            int bodyLine = readMemberBodyLine(reader, utf8);
            if (bodyLine > 0 && methodName != null && methodDescriptor != null) {
                methodBodyLines.put(methodName + methodDescriptor, bodyLine);
            }
        }

        String sourceFile = "";
        int classAttributesCount = reader.u2();
        for (int attributeIndex = 0; attributeIndex < classAttributesCount; attributeIndex++) {
            int nameIndex = reader.u2();
            long length = reader.u4();
            int end = reader.position() + (int) length;
            if ("SourceFile".equals(utf8[nameIndex])) {
                sourceFile = utf8[reader.u2()];
            }
            reader.position(end);
        }

        return new ClassSourceInfo(sourceFile == null ? "" : sourceFile, Map.copyOf(methodBodyLines));
    }

    private static void skipMembers(Reader reader) {
        int membersCount = reader.u2();
        for (int memberIndex = 0; memberIndex < membersCount; memberIndex++) {
            reader.skip(6);
            skipAttributes(reader);
        }
    }

    private static void skipAttributes(Reader reader) {
        int attributesCount = reader.u2();
        for (int attributeIndex = 0; attributeIndex < attributesCount; attributeIndex++) {
            reader.skip(2);
            reader.skip(reader.u4());
        }
    }

    private static int readMemberBodyLine(Reader reader, String[] utf8) {
        int attributesCount = reader.u2();
        int bodyLine = -1;
        for (int attributeIndex = 0; attributeIndex < attributesCount; attributeIndex++) {
            int nameIndex = reader.u2();
            long length = reader.u4();
            int end = reader.position() + (int) length;
            if ("Code".equals(utf8[nameIndex])) {
                int line = readCodeLine(reader, utf8);
                if (line > 0) {
                    bodyLine = bodyLine < 0 ? line : Math.min(bodyLine, line);
                }
            }
            reader.position(end);
        }
        return bodyLine;
    }

    private static int readCodeLine(Reader reader, String[] utf8) {
        reader.skip(4);
        reader.skip(reader.u4());
        reader.skip(8L * reader.u2());

        int line = -1;
        int attributesCount = reader.u2();
        for (int attributeIndex = 0; attributeIndex < attributesCount; attributeIndex++) {
            int nameIndex = reader.u2();
            long length = reader.u4();
            int end = reader.position() + (int) length;
            if ("LineNumberTable".equals(utf8[nameIndex])) {
                int entriesCount = reader.u2();
                for (int entryIndex = 0; entryIndex < entriesCount; entryIndex++) {
                    reader.skip(2);
                    int number = reader.u2();
                    if (number > 0) {
                        line = line < 0 ? number : Math.min(line, number);
                    }
                }
            }
            reader.position(end);
        }
        return line;
    }

    private static final class Reader {

        private final byte[] data;
        private int position;

        private Reader(byte[] data) {
            this.data = data;
        }

        private int position() {
            return position;
        }

        private void position(int newPosition) {
            check(newPosition);
            position = newPosition;
        }

        private int u1() {
            check(position + 1);
            return data[position++] & 0xFF;
        }

        private int u2() {
            return (u1() << 8) | u1();
        }

        private long u4() {
            return ((long) u2() << 16) | u2();
        }

        private void skip(long count) {
            position((int) Math.min(data.length, position + count));
        }

        private String utf8() {
            int length = u2();
            check(position + length);
            String value = new String(data, position, length, StandardCharsets.UTF_8);
            position += length;
            return value;
        }

        private void check(int end) {
            if (end < 0 || end > data.length) {
                throw new IllegalStateException("Unexpected end of class file");
            }
        }
    }
}
