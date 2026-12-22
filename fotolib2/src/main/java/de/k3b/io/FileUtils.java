/*
 * This file is part of SimplyPhotos (fork of AndroFotoFinder / #APhotoManager by k3b).
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
package de.k3b.io;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Binary-compatibility shim, do not use from this project's code.
 *
 * The prebuilt k3b ToGoZip library ({@code com.github.k3b.ToGoZip:libK3bZip}) was compiled
 * against this class when it still lived in fotolib2 as {@code de.k3b.io.FileUtils}. The class
 * is now {@link com.simplytools.simplyphotos.lib.io.FileUtils}; this shim keeps exactly the
 * methods that library calls (found with {@code javap -c}) and delegates to the real ones.
 * Without it the zip backup fails with {@code NoClassDefFoundError} and R8 refuses the release
 * build. Keep the signatures unchanged.
 */
public final class FileUtils {
    private FileUtils() {
    }

    public static void close(Closeable stream, Object source) {
        com.simplytools.simplyphotos.lib.io.FileUtils.close(stream, source);
    }

    public static void copyStream(OutputStream outputStream, InputStream inputStream, byte[] buffer)
            throws IOException {
        com.simplytools.simplyphotos.lib.io.FileUtils.copyStream(outputStream, inputStream, buffer);
    }

    public static String fixPath(String path) {
        return com.simplytools.simplyphotos.lib.io.FileUtils.fixPath(path);
    }

    public static String readFile(InputStream is, byte[] buffer) throws IOException {
        return com.simplytools.simplyphotos.lib.io.FileUtils.readFile(is, buffer);
    }

    public static File tryGetCanonicalFile(File file) {
        return com.simplytools.simplyphotos.lib.io.FileUtils.tryGetCanonicalFile(file);
    }
}
