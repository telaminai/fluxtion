package com.telamin.fluxtion.web;

import com.telamin.fluxtion.runtime.audit.BinaryLogRecord;
import com.telamin.fluxtion.builder.DataFlowBuilder;
import org.junit.Test;
import com.telamin.fluxtion.runtime.audit.EventLogManager;
import java.lang.reflect.Field;
import static org.junit.Assert.assertNull;
import org.objectweb.asm.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import static org.junit.Assert.assertTrue;

/** Guards primitive static fields unsupported by browser Java reflection. */
public class BrowserPrimitiveReflectionTest {
    // Created in EventLogManager.init, so not reachable while a graph is built.
    private static final Set<String> DEFERRED_BINARY_FIELDS = new HashSet<>(Arrays.asList(
        "TAG_DOUBLE:B", "TAG_LONG:B", "TAG_INT:B", "TAG_CHAR:B", "TAG_CHARSEQ:B", "TAG_OBJECT:B", "TAG_BOOL:B", "TAG_TRACE:B", "TAG_FAILURE:B", "MARKER_ID:S"));

    @Test public void binaryRecordIsAbsentUntilRuntimeInitialisation() throws Exception {
        EventLogManager manager = new EventLogManager(null).binaryRecord(true);
        Field field = EventLogManager.class.getDeclaredField("logRecord");
        field.setAccessible(true);
        assertNull("Binary record must not exist during graph construction", field.get(manager));
    }

    @Test public void ownStaticPrimitiveFieldsAreReadableInBrowserJava() throws Exception {
        Set<String> violations = new TreeSet<>();
        Set<Path> roots = new HashSet<>();
        for (Class<?> type : Arrays.asList(BinaryLogRecord.class, DataFlowBuilder.class,
                com.telamin.fluxtion.builder.generation.config.EventProcessorConfig.class,
                Class.forName("com.telamin.fluxtion.builder.flowfunction.BrowserBuildConfigConsumer", false, getClass().getClassLoader()))) {
            roots.add(Paths.get(type.getProtectionDomain().getCodeSource().getLocation().toURI()));
        }
        for (Path root : roots) {
            if (Files.isDirectory(root)) {
                try (java.util.stream.Stream<Path> files = Files.walk(root.resolve("com/telamin/fluxtion"))) {
                    for (Path path : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".class"))::iterator) {
                        inspect(Files.readAllBytes(path), violations);
                    }
                }
            } else {
                try (JarFile jar = new JarFile(root.toFile())) {
                    Enumeration<JarEntry> entries = jar.entries();
                    while (entries.hasMoreElements()) {
                        JarEntry entry = entries.nextElement();
                        if (entry.getName().startsWith("com/telamin/fluxtion/") && entry.getName().endsWith(".class")) {
                            try (InputStream in = jar.getInputStream(entry)) {
                                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                                byte[] buffer = new byte[8192]; int count;
                                while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
                                inspect(bytes.toByteArray(), violations);
                            }
                        }
                    }
                }
            }
        }
        assertTrue("Static primitive fields unsupported by browser reflection: " + violations, violations.isEmpty());
    }
    private static void inspect(byte[] bytes, Set<String> violations) {
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if ((access & Opcodes.ACC_STATIC) != 0 && Arrays.asList("B", "S", "C", "F").contains(descriptor)) {
                    if (reader.getClassName().equals("com/telamin/fluxtion/runtime/audit/BinaryLogRecord")
                        && DEFERRED_BINARY_FIELDS.contains(name + ":" + descriptor)) return null;
                    violations.add(reader.getClassName().replace('/', '.') + "#" + name + ":" + descriptor);
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }
}
