/*
 * Copyright (c) 2015-2020 by k3b.
 *
 * This file is part of AndroFotoFinder / #APhotoManager.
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
package com.simplytools.simplyphotos.queries;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;

import java.sql.Date;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.simplytools.simplyphotos.autotag.AutoTagDb;
import com.simplytools.simplyphotos.lib.LibGlobal;
import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.android.util.StorageAccess;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.lib.database.QueryParameter;
import com.simplytools.simplyphotos.lib.io.AlbumFile;
import com.simplytools.simplyphotos.lib.io.IProgessListener;
import com.simplytools.simplyphotos.lib.io.ListUtils;
import com.simplytools.simplyphotos.lib.io.StringUtils;
import com.simplytools.simplyphotos.lib.io.VISIBILITY;

import static com.simplytools.simplyphotos.queries.FotoSql.QUERY_TYPE_UNDEFINED;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_DATE_ADDED;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_DATE_TAKEN;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_EXT_MEDIA_TYPE;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_EXT_RATING;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_EXT_TITLE;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_LAST_MODIFIED;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_LAT;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_LON;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_ORIENTATION;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_PATH;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_PK;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL_SIZE;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_COL__IMPL_DISPLAY_NAME;
import static com.simplytools.simplyphotos.queries.FotoSql.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME;
import static com.simplytools.simplyphotos.tagDB.TagSql.SQL_COL_EXT_DESCRIPTION;
import static com.simplytools.simplyphotos.tagDB.TagSql.SQL_COL_EXT_TAGS;
import static com.simplytools.simplyphotos.tagDB.TagSql.SQL_COL_EXT_XMP_LAST_MODIFIED_DATE;

/**
 * Access Media Data through stand alone database-table.
 * <p>
 * Since Android-10 (api 29) using sqLite functions as content-provider-columns is not possible anymore.
 * Therefore apm uses a copy of contentprovider MediaStore.Images with same column names.
 */
public class MediaDBRepository implements IMediaRepositoryApi {
    public static final String LOG_TAG = FotoSql.LOG_TAG + "DB";

    // #155
    public static final boolean debugEnabledSqlRefresh = true;

    private static final String MODUL_NAME = MediaContentproviderRepositoryImpl.class.getName();
    private static String currentUpdateReason = null;
    private static long currentUpdateId = 1;
    private static int transactionNumber = 0;
    private final SQLiteDatabase db;

    public MediaDBRepository(SQLiteDatabase db) {
        this.db = db;
    }

    @Override
    public Cursor createCursorForQuery(StringBuilder out_debugMessage, String dbgContext,
                                       QueryParameter parameters, VISIBILITY visibility,
                                       CancellationSignal cancellationSignal) {
        if (visibility != null) FotoSql.setWhereVisibility(parameters, visibility);
        return createCursorForQuery(out_debugMessage, dbgContext,
                parameters.toWhere(), parameters.toAndroidParameters(),
                parameters.toGroupBy(), parameters.toHaving(),
                parameters.toOrderBy(),
                cancellationSignal, parameters.toColumns()
        );
    }

    @Override
    public Cursor createCursorForQuery(StringBuilder out_debugMessage, String dbgContext, String from,
                                       String sqlWhereStatement, String[] sqlWhereParameters,
                                       String sqlSortOrder, CancellationSignal cancellationSignal,
                                       String... sqlSelectColums) {
        return createCursorForQuery(out_debugMessage, dbgContext,
                sqlWhereStatement, sqlWhereParameters,
                null, null,
                sqlSortOrder, cancellationSignal, sqlSelectColums);
    }

    /**
     * every cursor query should go through this. adds logging if enabled
     */
    private Cursor createCursorForQuery(StringBuilder out_debugMessage, String dbgContext,
                                        String sqlWhereStatement, String[] selectionArgs, String groupBy,
                                        String having, String sqlSortOrder,
                                        CancellationSignal cancellationSignal, final String... sqlSelectColums) {
        Cursor query = null;
        sqlWhereStatement = AutoTagDb.includeAutoTags(
                FotoSql.includeVideos(sqlWhereStatement, Global.showVideos));

        Exception excpetion = null;
        try {

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                query = db.query(false, Impl.table, sqlSelectColums, sqlWhereStatement, selectionArgs,
                        groupBy, having, sqlSortOrder, null, cancellationSignal);
            } else {
                query = db.query(false, Impl.table, sqlSelectColums, sqlWhereStatement, selectionArgs,
                        groupBy, having, sqlSortOrder, null);
            }

        } catch (Exception ex) {
            excpetion = ex;
        } finally {
            if ((excpetion != null) || Global.debugEnabledSql || (out_debugMessage != null)) {
                final int count = (query == null) ? 0 : query.getCount();
                StringBuilder message = StringUtils.appendMessage(out_debugMessage, excpetion,
                        dbgContext, MODUL_NAME +
                                ".createCursorForQuery:\n",
                        QueryParameter.toString(sqlSelectColums, null, Impl.table, sqlWhereStatement,
                                selectionArgs, sqlSortOrder, count));
                if (out_debugMessage == null) {
                    Log.i(LOG_TAG, message.toString(), excpetion);
                } // else logging is done by caller
            }
        }

        return query;
    }

    @Override
    public int execUpdate(String dbgContext, long id, ContentValues values) {
        return exexUpdateImpl(dbgContext, values, FotoSql.FILTER_COL_PK, new String[]{Long.toString(id)});
    }

    @Override
    public int execUpdate(String dbgContext, String path, ContentValues values, VISIBILITY visibility) {
        return exexUpdateImpl(dbgContext, values, FotoSql.getFilterExprPathLikeWithVisibility(visibility), new String[]{path});
    }

    /**
     * return id of inserted item
     *
     * @param dbgContext
     * @param dbUpdateFilterJpgFullPathName
     * @param values
     * @param visibility
     * @param updateSuccessValue
     */
    @Override
    public Long insertOrUpdateMediaDatabase(String dbgContext, String dbUpdateFilterJpgFullPathName,
                                            ContentValues values, VISIBILITY visibility, Long updateSuccessValue) {
        Long result = updateSuccessValue;

        int modifyCount = execUpdate(dbgContext, dbUpdateFilterJpgFullPathName,
                values, visibility);

        if (modifyCount == 0) {
            // update failed (probably becauce oldFullPathName not found. try insert it.
            FotoSql.addDateAdded(values);

            Uri uriWithId = execInsert(dbgContext, values);
            result = FotoSql.getId(uriWithId);
        }
        return result;
    }

    @Override
    public int exexUpdateImpl(String dbgContext, ContentValues values, String sqlWhere, String[] selectionArgs) {
        int result = -1;
        Exception excpetion = null;
        try {
            result = db.update(Impl.table, values, sqlWhere, selectionArgs);
            if (result != 0) {
                currentUpdateId++;
                currentUpdateReason = dbgContext;
            }
        } catch (Exception ex) {
            excpetion = ex;
        } finally {
            if ((excpetion != null) || ((dbgContext != null) && (Global.debugEnabledSql || LibGlobal.debugEnabledJpg))) {
                Log.i(LOG_TAG, dbgContext + ":" +
                        MODUL_NAME +
                        ".exexUpdate " + excpetion + "\n" +
                        QueryParameter.toString(null, values.toString(), FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME,
                                sqlWhere, selectionArgs, null, result), excpetion);
            }
        }
        return result;
    }

    @Override
    public ContentValues getDbContent(long id) {
        Cursor c = null;
        try {
            c = this.createCursorForQuery(null, "getDbContent",
                    Impl.table, FotoSql.FILTER_COL_PK, new String[]{"" + id}, null, null, "*");
            if (c.moveToNext()) {
                ContentValues values = new ContentValues();
                DatabaseUtils.cursorRowToContentValues(c, values);
                return values;
            }
        } catch (Exception ex) {
            Log.e(LOG_TAG, MODUL_NAME +
                    ".getDbContent(id=" + id + ") failed", ex);
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    /**
     * every database insert should go through this. adds logging if enabled
     *
     * @param dbgContext
     * @param values
     */
    @Override
    public Uri execInsert(String dbgContext, ContentValues values) {
        long result = 0;
        Exception excpetion = null;
        try {
            // on my android-4.4 insert with media_type=1001 (private) does insert with media_type=1 (image)
            result = db.insert(Impl.table, null, values);
            if (result > 0) {
                currentUpdateId++;
                currentUpdateReason = dbgContext;
            }

        } catch (Exception ex) {
            excpetion = ex;
        } finally {
            if ((excpetion != null) || Global.debugEnabledSql || LibGlobal.debugEnabledJpg) {
                Log.i(LOG_TAG, dbgContext + ":" +
                        MODUL_NAME +
                        ".execInsert " + excpetion + " " +
                        values.toString() + " => " + result + " " + excpetion, excpetion);
            }
        }
        return Uri.parse("content://apm/photo/" + result);
    }

    /**
     * Deletes media items specified by where with the option to prevent cascade delete of the image.
     *
     * @param dbgContext
     * @param where
     * @param selectionArgs
     * @param preventDeleteImageFile
     */
    @Override
    public int deleteMedia(String dbgContext, String where, String[] selectionArgs, boolean preventDeleteImageFile) {
        String[] lastSelectionArgs = selectionArgs;
        String lastUsedWhereClause = where;
        int delCount = 0;
        try {
            if (preventDeleteImageFile) {
                // set SQL_COL_PATH empty so sql-delete cannot cascade delete the referenced image-file via delete trigger
                ContentValues values = new ContentValues();
                values.put(FotoSql.SQL_COL_PATH, FotoSql.DELETED_FILE_MARKER);
                values.put(FotoSql.SQL_COL_EXT_MEDIA_TYPE, 0); // so it will not be shown as image any more
                exexUpdateImpl(dbgContext + "-a: " +
                                MODUL_NAME +
                                ".deleteMedia: ",
                        values, lastUsedWhereClause, lastSelectionArgs);

                lastUsedWhereClause = FotoSql.SQL_COL_PATH + " is null";
                lastSelectionArgs = null;
                delCount = db.delete(Impl.table, lastUsedWhereClause, lastSelectionArgs);
                if (Global.debugEnabledSql || LibGlobal.debugEnabledJpg) {
                    Log.i(LOG_TAG, dbgContext + "-b: " +
                            MODUL_NAME +
                            ".deleteMedia delete\n" +
                            QueryParameter.toString(null, null, FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME,
                                    lastUsedWhereClause, lastSelectionArgs, null, delCount));
                }
            } else {
                delCount = db.delete(Impl.table, lastUsedWhereClause, lastSelectionArgs);
                if (Global.debugEnabledSql || LibGlobal.debugEnabledJpg) {
                    Log.i(LOG_TAG, dbgContext + ": " +
                            MODUL_NAME +
                            ".deleteMedia\ndelete " +
                            QueryParameter.toString(null, null,
                                    FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME,
                                    lastUsedWhereClause, lastSelectionArgs, null, delCount));
                }
            }
            if (delCount > 0) {
                currentUpdateId++;
                currentUpdateReason = dbgContext;
            }

        } catch (Exception ex) {
            // null pointer exception when delete matches not items??
            final String msg = dbgContext + ": Exception in " +
                    MODUL_NAME +
                    ".deleteMedia:\n" +
                    QueryParameter.toString(null, null, FotoSqlBase.SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME,
                            lastUsedWhereClause, lastSelectionArgs, null, -1)
                    + " : " + ex.getMessage();
            Log.e(LOG_TAG, msg, ex);

        }
        return delCount;
    }

    @Override
    public long getCurrentUpdateId() {
        return currentUpdateId;
    }

    @Override
    public boolean mustRequery(long updateId) {
        final boolean modified = currentUpdateId != updateId;
        if (modified && MediaDBRepository.debugEnabledSqlRefresh) {
            Log.i(MediaDBRepository.LOG_TAG, "mustRequery: true because of " + currentUpdateReason);
        }
        return modified;
    }

    /** lets every open gallery see that the local copy changed behind the repository's back */
    static void markChanged(String reason) {
        currentUpdateId++;
        currentUpdateReason = reason;
    }

    /** What one {@link Impl#syncMediaCopy} changed in the local copy. */
    public static final class SyncResult {
        public final int removed;
        public final int added;
        public final int updated;

        SyncResult(int removed, int added, int updated) {
            this.removed = removed;
            this.added = added;
            this.updated = updated;
        }

        SyncResult plus(SyncResult other) {
            return new SyncResult(removed + other.removed, added + other.added, updated + other.updated);
        }

        public boolean hasChanges() {
            return (removed + added + updated) > 0;
        }

        @Override
        public String toString() {
            return "removed " + removed + ", added " + added + ", updated " + updated;
        }
    }

    @Override
    public void beginTransaction() {
        if (Global.debugEnabledSql) {
            Log.i(LOG_TAG, "beginTransaction #" + (++transactionNumber));
        }

        db.beginTransaction();
    }

    @Override
    public void setTransactionSuccessful() {
        if (Global.debugEnabledSql) {
            Log.i(LOG_TAG, "setTransactionSuccessful #" + transactionNumber);
        }
        db.setTransactionSuccessful();
    }

    @Override
    public void endTransaction() {
        if (Global.debugEnabledSql) {
            Log.i(LOG_TAG, "endTransaction #" + transactionNumber);
        }
        db.endTransaction();
    }

    public static class Impl {
        /**
         * SQL to create copy of contentprovider MediaStore.Images.
         * copied from android-4.4 android database. Removed columns not used
         */
        public static final String[] DDL = new String[]{
                "DROP TABLE IF EXISTS \"files\"",
                "CREATE TABLE \"files\" (\n" +
                        "\t_id INTEGER PRIMARY KEY AUTOINCREMENT,\n" +
                        "\t_size INTEGER,\n" +
                        "\tdate_added INTEGER,\n" +
                        "\tdate_modified INTEGER,\n" +
                        "\tdatetaken INTEGER,\n" +
                        "\torientation INTEGER,\n" +
                        "\tduration INTEGER,\n" +
                        "\tbookmark INTEGER,\n" +
                        "\tmedia_type INTEGER,\n" +
                        "\twidth INTEGER,\n" +
                        "\theight INTEGER,\n" +

                        "\t_data TEXT UNIQUE COLLATE NOCASE,\n" +
                        "\ttitle TEXT,\n" +
                        "\tdescription TEXT,\n" +
                        "\t_display_name TEXT,\n" +
                        "\tmime_type TEXT,\n" +
                        "\ttags TEXT,\n" +

                        "\tlatitude DOUBLE,\n" +
                        "\tlongitude DOUBLE\n" +
                        "\t )",
                "CREATE INDEX media_type_index ON files(media_type)",
                "CREATE INDEX path_index ON files(_data)",
                "CREATE INDEX sort_index ON files(datetaken ASC, _id ASC)",
                "CREATE INDEX title_idx ON files(title)",
        };

        public static final String table = "files";
        // same colum order as in DDL
        private static final String[] USED_MEDIA_COLUMNS = new String[]{
                // INTEGER 0 .. 10
                SQL_COL_PK,
                SQL_COL_DATE_ADDED,
                SQL_COL_LAST_MODIFIED,
                SQL_COL_SIZE,
                SQL_COL_DATE_TAKEN,
                SQL_COL_ORIENTATION,
                SQL_COL_EXT_XMP_LAST_MODIFIED_DATE, // duration
                SQL_COL_EXT_RATING, // bookmark
                SQL_COL_EXT_MEDIA_TYPE,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,

                // TEXT 11 .. 16
                SQL_COL_PATH, // _data
                SQL_COL_EXT_TITLE,
                SQL_COL_EXT_DESCRIPTION,
                SQL_COL__IMPL_DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                SQL_COL_EXT_TAGS,

                // DOUBLE 17..18
                SQL_COL_LAT,
                SQL_COL_LON,
        };

        private static final int intMin = 0;
        private static final int intMax = 10;
        private static final int txtMin = 11;
        private static final int txtMax = 16;
        private static final int dblMin = 17;
        private static final int dblMax = 18;

        private static final int colID = 0;
        private static final int colDATE_ADDED = 1;
        private static final int colLAST_MODIFIED = 2;
        private static final int colPATH = 11; // _data

        /** what a sync compares to find rows that changed; _id first */
        private static final String[] SYNC_KEY_COLUMNS = new String[]{
                SQL_COL_PK, SQL_COL_LAST_MODIFIED, SQL_COL_PATH, SQL_COL_SIZE};
        /** index into {@link #SYNC_KEY_COLUMNS} */
        private static final int SYNC_KEY_PATH = 2;
        private static final int SYNC_CHUNK_SIZE = 500;
        /** time for others to use the database between two steps of a sync */
        private static final int SYNC_PAUSE_MILLIS = 10;

        /**
         * Indexes into {@link #USED_MEDIA_COLUMNS} that a sync copies into existing rows. Left out:
         * duration (xmp date), bookmark (rating), description, tags, latitude and longitude, which
         * MediaStore no longer returns on android 10+ and only this app keeps.
         */
        private static final int[] MEDIA_STORE_OWNED_COLUMNS = new int[]{1, 2, 3, 4, 5, 8, 9, 10, 11, 12, 14, 15};
        private static final String FILTER_EXPR_AFFECTED_FILES
                = "(" + FotoSql.FILTER_EXPR_PRIVATE_PUBLIC
                + " OR " + SQL_COL_PATH + " like '%" + AlbumFile.SUFFIX_VALBUM + "' "
                + " OR " + SQL_COL_PATH + " like '%" + AlbumFile.SUFFIX_QUERY + "' "
                + ")";
        private static final QueryParameter queryGetAllColumns = new QueryParameter()
                .setID(QUERY_TYPE_UNDEFINED)
                .addColumn(USED_MEDIA_COLUMNS)
                .addFrom(SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME)
                .addWhere(FILTER_EXPR_AFFECTED_FILES);

        /**
         * Legacy image/video columns that newer MediaStore versions (seen on API 37) reject in a
         * MediaStore.Files projection. The app keeps rating, description and tags in them; when
         * they are rejected the copy leaves them NULL and the media scanner fills them from
         * the photos' EXIF/XMP.
         */
        private static final String[] LEGACY_MEDIA_COLUMNS = new String[]{
                SQL_COL_EXT_RATING, SQL_COL_EXT_DESCRIPTION, SQL_COL_EXT_TAGS};

        private static final QueryParameter queryGetAllColumnsWithoutLegacy = new QueryParameter()
                .setID(QUERY_TYPE_UNDEFINED)
                .addColumn(ColumnLayoutCursor.without(USED_MEDIA_COLUMNS, LEGACY_MEDIA_COLUMNS))
                .addFrom(SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME)
                .addWhere(FILTER_EXPR_AFFECTED_FILES);

        private static boolean isLomg(int index) {
            return index >= intMin && index <= intMax;
        }

        // private Object get(Cursor cursor, columIndex)

        private static boolean isString(int index) {
            return index >= txtMin && index <= txtMax;
        }

        private static boolean isDouble(int index) {
            return index >= dblMin && index <= dblMax;
        }

        private static String getSqlInsertWithParams() {
            StringBuilder sql = new StringBuilder();

            sql.append("INSERT INTO ").append(table).append("(").append(USED_MEDIA_COLUMNS[0]);
            for (int i = 1; i < USED_MEDIA_COLUMNS.length; i++) {
                sql.append(", ").append(USED_MEDIA_COLUMNS[i]);
            }
            sql.append(") VALUES (?");
            for (int i = 1; i < USED_MEDIA_COLUMNS.length; i++) {
                sql.append(", ?");
            }
            sql.append(")");
            return sql.toString();
        }

        private static String getSqlUpdateWithParams() {
            StringBuilder sql = new StringBuilder();

            sql.append("UPDATE ").append(table).append(" SET ");
            for (int i = 1; i < USED_MEDIA_COLUMNS.length; i++) {
                if (i > 1) sql.append(", ");
                sql.append(USED_MEDIA_COLUMNS[i]).append("=?");
            }
            sql.append(" WHERE ").append(USED_MEDIA_COLUMNS[0]).append("=?");
            return sql.toString();
        }

        private static int bindAndExecUpdate(Cursor c, SQLiteStatement sql) {
            sql.clearBindings();

            // sql where
            sql.bindLong(dblMax + 1, c.getLong(intMin));

            for (int i = intMin + 1; i <= intMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindLong(i, c.getLong(i));
                }
            }
            for (int i = txtMin; i <= txtMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindString(i, c.getString(i));
                }
            }
            for (int i = dblMin; i <= dblMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindDouble(i, c.getDouble(i));
                }
            }
            return sql.executeUpdateDelete();
        }

        private static void bindAndExecInsert(Cursor c, SQLiteStatement sql) {
            sql.clearBindings();

            for (int i = intMin; i <= intMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindLong(i + 1, c.getLong(i));
                }
            }
            for (int i = txtMin; i <= txtMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindString(i + 1, c.getString(i));
                }
            }
            for (int i = dblMin; i <= dblMax; i++) {
                if (!c.isNull(i)) {
                    sql.bindDouble(i + 1, c.getDouble(i));
                }
            }
            sql.executeInsert();
        }

        private static ContentValues getContentValues(Cursor cursor, ContentValues destination) {
            destination.clear();
            int colCount = cursor.getColumnCount();
            String columnName;
            for (int i = 0; i < colCount; i++) {
                columnName = cursor.getColumnName(i);
                if (cursor.isNull(i)) {
                    destination.putNull(columnName);
                } else if (isLomg(i)) {
                    destination.put(columnName, cursor.getLong(i));
                } else if (isString(i)) {
                    destination.put(columnName, cursor.getString(i));
                } else if (isDouble(i)) {
                    destination.put(columnName, cursor.getDouble(i));
                }
            }
            return destination;
        }

        public static void clearMedaiCopy(SQLiteDatabase db) {
            try {
                db.execSQL("DROP TABLE " + table);
            } catch (Exception ex) {
                // Log.e(LOG_TAG, "FotoSql.execGetFotoPaths() Cannot get path from: " + FotoSql.SQL_COL_PATH + " like '" + pathFilter +"'", ex);
            } finally {
            }
        }


        /**
         * MediaStore keeps entries of files that were deleted behind its back (adb, a PC, another
         * app without a media scan). Copying them shows photos that do not exist.
         *
         * @return true if path names a file that is not on disk any more
         */
        static boolean isMissingFile(String path) {
            return (path != null) && (path.length() > 0) && !new java.io.File(path).exists();
        }

        public static int updateMedaiCopy(Context context, SQLiteDatabase db, Date lastUpdate, IProgessListener progessListener) {
            int progress = 0;
            int missingCount = 0;
            // without file access exists() can not tell a deleted file from a hidden one
            final boolean skipMissingFiles = StorageAccess.isGranted(context);
            java.util.Date startTime = new java.util.Date();

            QueryParameter query = queryGetAllColumns;
            QueryParameter queryWithoutLegacy = queryGetAllColumnsWithoutLegacy;
            long _lastUpdate = (lastUpdate != null) ? (lastUpdate.getTime() / 1000L) : 0L;

            if (_lastUpdate != 0) {
                query = new QueryParameter().getFrom(queryGetAllColumns);
                FotoSql.addWhereDateModifiedMinMax(query, _lastUpdate, 0);
                queryWithoutLegacy = new QueryParameter().getFrom(queryGetAllColumnsWithoutLegacy);
                FotoSql.addWhereDateModifiedMinMax(queryWithoutLegacy, _lastUpdate, 0);
            }
            Cursor c = null;
            SQLiteStatement sqlInsert = null;
            SQLiteStatement sqlUpdate = null;
            SQLiteStatement lastSql = null;
            boolean isUpdate = false;
            int itemCount = 0;
            int insertCout = 0;
            int updateCount = 0;
            // ContentValues contentValues = new ContentValues();
            boolean transactionStarted = false;
            try {
                db.beginTransaction(); // Performance boost: all db-inserts/updates in one transaction
                transactionStarted = true;

                if (progessListener != null) progessListener.onProgress(progress, 0,
                        context.getString(R.string.load_db_menu_title));

                c = openSourceCursor(context, "updateMedaiCopy-source", query, queryWithoutLegacy);
                if (c == null) {
                    // The media provider rejected the source query: no storage access yet at
                    // startup, or a query it no longer allows. Keep whatever the local db
                    // already has and let the gallery retry once access is granted, instead of
                    // dying with a NullPointerException inside Application.onCreate.
                    Log.e(LOG_TAG, "updateMedaiCopy: source query failed, keeping the current media db");
                    return progress;
                }
                itemCount = c.getCount();

                sqlInsert = db.compileStatement(getSqlInsertWithParams());
                sqlUpdate = db.compileStatement(getSqlUpdateWithParams());
                while (c.moveToNext()) {
                    // getContentValues(c, contentValues);

                    if (skipMissingFiles && isMissingFile(c.getString(colPATH))) {
                        missingCount++;
                        continue;
                    }

                    isUpdate = (c.getLong(colDATE_ADDED) <= _lastUpdate);

                    if (isUpdate) {
                        updateCount++;
                        lastSql = sqlUpdate;
                        isUpdate = bindAndExecUpdate(c, sqlUpdate) > 0;
                        // 0 affected update rows: must insert
                    }

                    if (!isUpdate) {
                        insertCout++;
                        lastSql = sqlInsert;
                        bindAndExecInsert(c, sqlInsert);
                    }

                    lastSql = null;
                    // save(db, c, contentValues, _lastUpdate);
                    if ((progessListener != null) && (progress % 100) == 0) {
                        if (!progessListener.onProgress(progress, itemCount, context.getString(R.string.scanner_update_result_format, progress))) {
                            // canceled in gui thread
                            return -progress;
                        }
                    }
                    progress++;
                }
                db.setTransactionSuccessful(); // This commits the transaction if there were no exceptions
                if (Global.debugEnabledSql) {
                    java.util.Date endTime = new java.util.Date();
                    final String message = "MediaDBRepository.updateMedaiCopy(inserted:" + insertCout +
                            ", updated:" + updateCount +
                            ", skipped missing files:" + missingCount +
                            ", toal:" + progress +
                            " / " + itemCount +
                            ") in " + ((endTime.getTime() - startTime.getTime()) / 1000) +
                            " Secs";
                    Log.i(LOG_TAG, message);
                }
            } catch (Exception ex) {
                java.util.Date endTime = new java.util.Date();
                final String message = "MediaDBRepository.updateMedaiCopy(inserted:" + insertCout +
                        ", updated:" + updateCount +
                        ", toal:" + progress +
                        " / " + itemCount +
                        ") in " + ((endTime.getTime() - startTime.getTime()) / 1000) +
                        " Secs";
                Log.e(LOG_TAG, "Cannot insert/update: " + lastSql + " from " + c + " in " + message, ex);
            } finally {
                // every one of these can still be null: the statements are compiled after the
                // source query, so a failing query used to leave sqlInsert null here and this
                // finally block threw a second, misleading NullPointerException
                if (sqlInsert != null) sqlInsert.close();
                if (sqlUpdate != null) sqlUpdate.close();
                if (transactionStarted) db.endTransaction();
                if (c != null) c.close();
            }

            if (Global.debugEnabled) {
                // Log.d(LOG_TAG, "FotoSql.execGetFotoPaths() result count=" + result.size());
            }
            return progress;
        }

        /**
         * Opens MediaStore rows in the column layout of {@link #USED_MEDIA_COLUMNS}.
         *
         * @return null if MediaStore rejected the query
         */
        private static Cursor openSourceCursor(Context context, String dbgContext,
                                               QueryParameter query, QueryParameter queryWithoutLegacy) {
            Cursor c = MediaContentproviderRepositoryImpl.createCursorForQuery(null, dbgContext, context,
                    query, null, null);
            if (c == null) {
                // newer MediaStore rejects the legacy columns: copy without them, padded
                // back to the column layout the bind loops expect
                Log.w(LOG_TAG, dbgContext + ": retrying without legacy columns "
                        + Arrays.toString(LEGACY_MEDIA_COLUMNS));
                c = MediaContentproviderRepositoryImpl.createCursorForQuery(null,
                        dbgContext + "-without-legacy", context, queryWithoutLegacy, null, null);
                if (c != null) c = new ColumnLayoutCursor(c, USED_MEDIA_COLUMNS);
            }
            return c;
        }

        /**
         * Brings the local copy in line with MediaStore without a rebuild: rows MediaStore no
         * longer has are removed, rows it has and the copy lacks are added (photos of an SD card
         * that came back, a restored backup), and rows whose date, path or size differ are updated.
         *
         * <p>Updates keep the columns that only this app fills on android 10+ (tags, rating,
         * description, xmp date, gps): MediaStore returns nothing for them any more.</p>
         *
         * <p>Every {@link #SYNC_CHUNK_SIZE} rows are saved on their own, so the gallery can read in
         * between. If a step fails, the steps before it stay, and the next sync does the rest.</p>
         *
         * @return what changed, or null if MediaStore could not be read or if already the first step
         * failed: then nothing was changed
         */
        public static SyncResult syncMediaCopy(Context context, SQLiteDatabase db) {
            // without file access every file looks missing, and MediaStore shows only a part
            if (!StorageAccess.isGranted(context)) return null;

            Differences differences = findDifferences(context, db);
            if (differences == null) return null;

            final List<Long> none = Collections.emptyList();
            SyncResult result = new SyncResult(0, 0, 0);
            boolean failed = false;
            try {
                for (List<Long> chunk : chunks(differences.removed)) {
                    result = result.plus(saveSyncStep(context, db, chunk, none, none));
                }
                for (List<Long> chunk : chunks(differences.added)) {
                    result = result.plus(saveSyncStep(context, db, differences.getReplacedBy(chunk), chunk, none));
                }
                for (List<Long> chunk : chunks(differences.changed)) {
                    result = result.plus(saveSyncStep(context, db, none, none, chunk));
                }
            } catch (RuntimeException ex) {
                failed = true;
                Log.e(LOG_TAG, "syncMediaCopy failed, saved so far: " + result, ex);
            }

            if (result.hasChanges()) {
                markChanged("syncMediaCopy");
                Log.i(LOG_TAG, "syncMediaCopy: " + result);
            } else if (failed) {
                return null;
            }
            return result;
        }

        /** Saves all of these rows or, if it throws, none of them. */
        private static SyncResult saveSyncStep(Context context, SQLiteDatabase db, List<Long> removed,
                                               List<Long> added, List<Long> changed) {
            SyncResult result;
            db.beginTransaction();
            try {
                if (!removed.isEmpty()) {
                    String whereIds = SQL_COL_PK + " in (" + ListUtils.toString(",", removed) + ")";
                    AppOwnedColumns.remember(db, whereIds);
                    db.delete(table, whereIds, null);
                }
                int addedCount = added.isEmpty() ? 0 : copyRows(context, db, added, false);
                int updatedCount = changed.isEmpty() ? 0 : copyRows(context, db, changed, true);
                db.setTransactionSuccessful();
                result = new SyncResult(removed.size(), addedCount, updatedCount);
            } finally {
                db.endTransaction();
            }
            SystemClock.sleep(SYNC_PAUSE_MILLIS);
            return result;
        }

        /** the ids of the rows that differ between MediaStore and the local copy */
        private static final class Differences {
            /** without the {@link #replaced} ones */
            final List<Long> removed = new ArrayList<>();
            final List<Long> added = new ArrayList<>();
            final List<Long> changed = new ArrayList<>();
            /**
             * added id to removed id of the same path: an edited photo that got a new id. Both are
             * saved in one step, or its tags would be lost if the app ended in between.
             */
            final Map<Long, Long> replaced = new HashMap<>();

            List<Long> getReplacedBy(List<Long> addedIds) {
                List<Long> result = new ArrayList<>();
                for (Long id : addedIds) {
                    Long old = replaced.get(id);
                    if (old != null) result.add(old);
                }
                return result;
            }
        }

        /** @return null if MediaStore could not be read or looks wrongly empty */
        private static Differences findDifferences(Context context, SQLiteDatabase db) {
            QueryParameter sourceKeys = new QueryParameter()
                    .addColumn(SYNC_KEY_COLUMNS)
                    .addFrom(SQL_TABLE_EXTERNAL_CONTENT_URI_FILE_NAME)
                    .addWhere(FILTER_EXPR_AFFECTED_FILES)
                    .addOrderBy(SQL_COL_PK);
            Cursor source = MediaContentproviderRepositoryImpl.createCursorForQuery(null,
                    "syncMediaCopy-keys", context, sourceKeys, null, null);
            if (source == null) {
                Log.w(LOG_TAG, "syncMediaCopy: MediaStore query failed, local copy left unchanged");
                return null;
            }
            Cursor local = null;
            try {
                local = db.query(table, SYNC_KEY_COLUMNS, null, null, null, null, SQL_COL_PK);
                if ((source.getCount() == 0) && (local.getCount() > 0)) {
                    // no access or a volume that is not ready: never take that as "all deleted"
                    Log.w(LOG_TAG, "syncMediaCopy: MediaStore returned nothing, local copy left unchanged");
                    return null;
                }

                Differences result = new Differences();
                Map<Long, String> removedPaths = new LinkedHashMap<>();
                Map<String, Long> addedByPath = new HashMap<>();

                boolean hasSource = source.moveToNext();
                boolean hasLocal = local.moveToNext();
                while (hasSource || hasLocal) {
                    long sourceId = hasSource ? source.getLong(0) : Long.MAX_VALUE;
                    long localId = hasLocal ? local.getLong(0) : Long.MAX_VALUE;
                    if (sourceId < localId) {
                        result.added.add(sourceId);
                        addedByPath.put(source.getString(SYNC_KEY_PATH), sourceId);
                        hasSource = source.moveToNext();
                    } else if (localId < sourceId) {
                        removedPaths.put(localId, local.getString(SYNC_KEY_PATH));
                        hasLocal = local.moveToNext();
                    } else {
                        if (!haveSameKeys(source, local)) result.changed.add(sourceId);
                        hasSource = source.moveToNext();
                        hasLocal = local.moveToNext();
                    }
                }
                for (Map.Entry<Long, String> old : removedPaths.entrySet()) {
                    Long newId = (old.getValue() == null) ? null : addedByPath.remove(old.getValue());
                    if (newId == null) {
                        result.removed.add(old.getKey());
                    } else {
                        result.replaced.put(newId, old.getKey());
                    }
                }
                return result;
            } finally {
                source.close();
                if (local != null) local.close();
            }
        }

        private static boolean haveSameKeys(Cursor source, Cursor local) {
            for (int i = 1; i < SYNC_KEY_COLUMNS.length; i++) {
                if (!TextUtils.equals(source.getString(i), local.getString(i))) return false;
            }
            return true;
        }

        private static List<List<Long>> chunks(List<Long> ids) {
            List<List<Long>> result = new ArrayList<>();
            for (int start = 0; start < ids.size(); start += SYNC_CHUNK_SIZE) {
                result.add(ids.subList(start, Math.min(ids.size(), start + SYNC_CHUNK_SIZE)));
            }
            return result;
        }

        /**
         * Copies the MediaStore rows of ids into the local copy. Rows whose file is gone are not
         * copied, and an existing local row of such a file is removed.
         *
         * @param update true: the rows exist locally and get the MediaStore owned columns only.
         *               false: the rows are new and are inserted with all columns.
         * @return number of copied rows
         */
        private static int copyRows(Context context, SQLiteDatabase db, List<Long> ids, boolean update) {
            String whereIds = SQL_COL_PK + " in (" + ListUtils.toString(",", ids) + ")";
            QueryParameter query = new QueryParameter().getFrom(queryGetAllColumns).addWhere(whereIds);
            QueryParameter queryWithoutLegacy = new QueryParameter().getFrom(queryGetAllColumnsWithoutLegacy)
                    .addWhere(whereIds);
            Cursor c = openSourceCursor(context, "syncMediaCopy-rows", query, queryWithoutLegacy);
            if (c == null) throw new IllegalStateException("syncMediaCopy: MediaStore rejected " + whereIds);

            SQLiteStatement sql = db.compileStatement(update ? getSqlUpdateMediaStoreOwnedColumns()
                    : getSqlInsertWithParams());
            int copied = 0;
            try {
                while (c.moveToNext()) {
                    long id = c.getLong(colID);
                    if (isMissingFile(c.getString(colPATH))) {
                        if (update) db.delete(table, SQL_COL_PK + "=" + id, null);
                        continue;
                    }
                    try {
                        if (update) {
                            bindAndExecUpdateMediaStoreOwnedColumns(c, sql);
                        } else {
                            bindAndExecInsert(c, sql);
                        }
                        copied++;
                    } catch (SQLException ex) {
                        // one odd row (a path an older row still holds) must not undo the whole sync
                        Log.w(LOG_TAG, "syncMediaCopy: cannot copy #" + id + " " + c.getString(colPATH), ex);
                    }
                }
            } finally {
                sql.close();
                c.close();
            }
            if (!update) AppOwnedColumns.restore(db, whereIds);
            return copied;
        }

        private static String getSqlUpdateMediaStoreOwnedColumns() {
            StringBuilder sql = new StringBuilder("UPDATE ").append(table).append(" SET ");
            for (int i = 0; i < MEDIA_STORE_OWNED_COLUMNS.length; i++) {
                if (i > 0) sql.append(", ");
                sql.append(USED_MEDIA_COLUMNS[MEDIA_STORE_OWNED_COLUMNS[i]]).append("=?");
            }
            sql.append(" WHERE ").append(SQL_COL_PK).append("=?");
            return sql.toString();
        }

        private static void bindAndExecUpdateMediaStoreOwnedColumns(Cursor c, SQLiteStatement sql) {
            sql.clearBindings();
            for (int i = 0; i < MEDIA_STORE_OWNED_COLUMNS.length; i++) {
                int col = MEDIA_STORE_OWNED_COLUMNS[i];
                if (c.isNull(col)) continue;
                if (isString(col)) {
                    sql.bindString(i + 1, c.getString(col));
                } else if (isDouble(col)) {
                    sql.bindDouble(i + 1, c.getDouble(col));
                } else {
                    sql.bindLong(i + 1, c.getLong(col));
                }
            }
            sql.bindLong(MEDIA_STORE_OWNED_COLUMNS.length + 1, c.getLong(colID));
            sql.executeUpdateDelete();
        }

        private static void save(SQLiteDatabase db, Cursor c, ContentValues contentValues, long lastUpdate) {
            boolean isNew = (c.getLong(colDATE_ADDED) > lastUpdate);

            if (isNew) {
                db.insert(table, null, contentValues);
            } else {
                String[] params = new String[]{"" + c.getLong(colID)};
                contentValues.remove(SQL_COL_PK);
                db.update(table, contentValues, FotoSql.FILTER_COL_PK, params);
            }
        }
    }
}
