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

/**
 * Binary-compatibility shim, do not use from this project's code.
 *
 * The prebuilt k3b ToGoZip library ({@code com.github.k3b.ToGoZip:libK3bZip}) was compiled
 * against this class when it still lived in fotolib2 as {@code de.k3b.io.StringUtils}. The
 * class is now {@link com.simplytools.simplyphotos.lib.io.StringUtils}; this shim keeps exactly
 * the methods that library calls and delegates to the real ones. See {@link FileUtils}.
 */
public final class StringUtils {
    private StringUtils() {
    }

    public static boolean isNullOrEmpty(String str) {
        return com.simplytools.simplyphotos.lib.io.StringUtils.isNullOrEmpty(str);
    }

    public static boolean isNullOrEmpty(CharSequence str) {
        return com.simplytools.simplyphotos.lib.io.StringUtils.isNullOrEmpty(str);
    }
}
