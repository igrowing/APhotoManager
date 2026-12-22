package de.k3b.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

/**
 * The prebuilt ToGoZip jar calls these exact static methods by their old names
 * (see {@code javap -c} on libK3bZip). A changed signature compiles fine here but fails
 * at runtime inside the zip backup, so the signatures are pinned.
 */
public class K3bLibraryShimTest {
    private static void assertStatic(Class<?> clazz, String name, Class<?> returnType, Class<?>... params)
            throws Exception {
        Method m = clazz.getMethod(name, params);
        assertTrue(name + " must be static", Modifier.isStatic(m.getModifiers()));
        assertEquals(name + " return type", returnType, m.getReturnType());
    }

    @Test
    public void fileUtilsKeepsSignaturesUsedByLibK3bZip() throws Exception {
        assertStatic(FileUtils.class, "close", void.class, Closeable.class, Object.class);
        assertStatic(FileUtils.class, "copyStream", void.class, OutputStream.class, InputStream.class, byte[].class);
        assertStatic(FileUtils.class, "fixPath", String.class, String.class);
        assertStatic(FileUtils.class, "readFile", String.class, InputStream.class, byte[].class);
        assertStatic(FileUtils.class, "tryGetCanonicalFile", File.class, File.class);
    }

    @Test
    public void stringUtilsKeepsSignaturesUsedByLibK3bZip() throws Exception {
        assertStatic(StringUtils.class, "isNullOrEmpty", boolean.class, String.class);
        assertStatic(StringUtils.class, "isNullOrEmpty", boolean.class, CharSequence.class);
    }

    @Test
    public void shimsDelegateToTheRenamedImplementation() throws Exception {
        byte[] data = "hello".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FileUtils.copyStream(out, new ByteArrayInputStream(data), new byte[2]);
        assertEquals("hello", out.toString("UTF-8"));

        assertEquals("hello", FileUtils.readFile(new ByteArrayInputStream(data), new byte[2]));
        assertEquals(com.simplytools.simplyphotos.lib.io.FileUtils.fixPath("/a//b/"), FileUtils.fixPath("/a//b/"));

        assertTrue(StringUtils.isNullOrEmpty((String) null));
        assertTrue(StringUtils.isNullOrEmpty((CharSequence) ""));
        assertFalse(StringUtils.isNullOrEmpty("x"));
    }
}
