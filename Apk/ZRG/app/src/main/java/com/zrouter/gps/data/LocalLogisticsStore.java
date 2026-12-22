package com.zrouter.gps.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LocalLogisticsStore extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "zrouter_logistics.db";
    private static final int DATABASE_VERSION = 1;
    private static final String TABLE_LOCATIONS = "queued_locations";
    private static final String TABLE_STOPS = "stops";
    private static final String TABLE_CHECKLIST = "trip_checklist";
    private static final String TABLE_INCIDENTS = "incidents";
    private static final String TABLE_EVENTS = "operation_events";
    private static final String TABLE_ROUTE_STATE = "route_state";

    private static final String[] CHECKLIST_ITEMS = {
            "vehicle",
            "cargo",
            "documents",
            "tires",
            "safety"
    };

    public static final class QueuedLocation {
        public final long id;
        public final String payload;

        private QueuedLocation(long id, String payload) {
            this.id = id;
            this.payload = payload;
        }
    }

    public static final class Stop {
        public final long id;
        public final String name;
        public final double latitude;
        public final double longitude;
        public final float radiusMeters;
        public final boolean inside;
        public final boolean visited;
        public final boolean delivered;

        private Stop(
                long id,
                String name,
                double latitude,
                double longitude,
                float radiusMeters,
                boolean inside,
                boolean visited,
                boolean delivered
        ) {
            this.id = id;
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
            this.radiusMeters = radiusMeters;
            this.inside = inside;
            this.visited = visited;
            this.delivered = delivered;
        }
    }

    public static final class Incident {
        public final long id;
        public final String type;
        public final String description;
        public final double latitude;
        public final double longitude;
        public final long createdAt;
        public final boolean resolved;
        public final boolean hasLocation;

        private Incident(
                long id,
                String type,
                String description,
                double latitude,
                double longitude,
                long createdAt,
                boolean resolved,
                boolean hasLocation
        ) {
            this.id = id;
            this.type = type;
            this.description = description;
            this.latitude = latitude;
            this.longitude = longitude;
            this.createdAt = createdAt;
            this.resolved = resolved;
            this.hasLocation = hasLocation;
        }
    }

    public static final class RouteOrigin {
        public final double latitude;
        public final double longitude;

        private RouteOrigin(double latitude, double longitude) {
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    public static final class OperationEvent {
        public final long id;
        public final String type;
        public final String title;
        public final String detail;
        public final double latitude;
        public final double longitude;
        public final long createdAt;
        public final boolean synced;
        public final boolean hasLocation;

        private OperationEvent(
                long id,
                String type,
                String title,
                String detail,
                double latitude,
                double longitude,
                long createdAt,
                boolean synced,
                boolean hasLocation
        ) {
            this.id = id;
            this.type = type;
            this.title = title;
            this.detail = detail;
            this.latitude = latitude;
            this.longitude = longitude;
            this.createdAt = createdAt;
            this.synced = synced;
            this.hasLocation = hasLocation;
        }
    }

    public LocalLogisticsStore(Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase database) {
        createTables(database);
    }

    @Override
    public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        if (oldVersion < 1) {
            createTables(database);
        }
    }

    private void createTables(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_LOCATIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "payload TEXT NOT NULL, "
                + "recorded_at INTEGER NOT NULL)");
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_STOPS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "latitude REAL NOT NULL, "
                + "longitude REAL NOT NULL, "
                + "radius_meters REAL NOT NULL, "
                + "inside INTEGER NOT NULL DEFAULT 0, "
                + "visited INTEGER NOT NULL DEFAULT 0, "
                + "delivered INTEGER NOT NULL DEFAULT 0)");
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CHECKLIST + " ("
                + "trip_id INTEGER NOT NULL, "
                + "item_id TEXT NOT NULL, "
                + "checked INTEGER NOT NULL DEFAULT 0, "
                + "updated_at INTEGER NOT NULL, "
                + "PRIMARY KEY (trip_id, item_id))");
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_INCIDENTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "type TEXT NOT NULL, "
                + "description TEXT NOT NULL, "
                + "latitude REAL, "
                + "longitude REAL, "
                + "created_at INTEGER NOT NULL, "
                + "resolved INTEGER NOT NULL DEFAULT 0)");
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_EVENTS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "type TEXT NOT NULL, "
                + "title TEXT NOT NULL, "
                + "detail TEXT NOT NULL, "
                + "latitude REAL, "
                + "longitude REAL, "
                + "created_at INTEGER NOT NULL, "
                + "synced INTEGER NOT NULL DEFAULT 0)");
        database.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_ROUTE_STATE + " ("
                + "id INTEGER PRIMARY KEY CHECK (id = 1), "
                + "trip_id INTEGER NOT NULL, "
                + "origin_latitude REAL NOT NULL, "
                + "origin_longitude REAL NOT NULL, "
                + "deviation_active INTEGER NOT NULL DEFAULT 0)");
    }

    public long queueLocation(String payload, long recordedAt) {
        if (payload == null || payload.trim().isEmpty()) {
            throw new IllegalArgumentException("Location payload cannot be empty.");
        }
        ContentValues values = new ContentValues();
        values.put("payload", payload);
        values.put("recorded_at", recordedAt);
        return getWritableDatabase().insertOrThrow(TABLE_LOCATIONS, null, values);
    }

    public List<QueuedLocation> getQueuedLocations(int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Location batch size must be positive.");
        }
        List<QueuedLocation> locations = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_LOCATIONS,
                new String[]{"id", "payload"},
                null,
                null,
                null,
                null,
                "id ASC",
                Integer.toString(limit)
        )) {
            while (cursor.moveToNext()) {
                locations.add(new QueuedLocation(
                        cursor.getLong(0),
                        cursor.getString(1)
                ));
            }
        }
        return locations;
    }

    public void removeQueuedLocation(long id) {
        getWritableDatabase().delete(TABLE_LOCATIONS, "id = ?", new String[]{Long.toString(id)});
    }

    public int getQueuedLocationCount() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_LOCATIONS,
                null
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    public long addStop(String name, double latitude, double longitude, float radiusMeters) {
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isEmpty()
                || !isValidCoordinate(latitude, longitude)
                || radiusMeters < 25f
                || radiusMeters > 5000f) {
            throw new IllegalArgumentException("Stop details are invalid.");
        }
        ContentValues values = new ContentValues();
        values.put("name", normalizedName);
        values.put("latitude", latitude);
        values.put("longitude", longitude);
        values.put("radius_meters", radiusMeters);
        return getWritableDatabase().insertOrThrow(TABLE_STOPS, null, values);
    }

    public List<Stop> getStops() {
        List<Stop> stops = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_STOPS,
                new String[]{
                        "id", "name", "latitude", "longitude",
                        "radius_meters", "inside", "visited", "delivered"
                },
                null,
                null,
                null,
                null,
                "id ASC"
        )) {
            while (cursor.moveToNext()) {
                stops.add(new Stop(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getDouble(2),
                        cursor.getDouble(3),
                        cursor.getFloat(4),
                        cursor.getInt(5) != 0,
                        cursor.getInt(6) != 0,
                        cursor.getInt(7) != 0
                ));
            }
        }
        return stops;
    }

    public void setStopState(long stopId, boolean inside, boolean visited) {
        ContentValues values = new ContentValues();
        values.put("inside", inside ? 1 : 0);
        values.put("visited", visited ? 1 : 0);
        getWritableDatabase().update(TABLE_STOPS, values, "id = ?",
                new String[]{Long.toString(stopId)});
    }

    public void confirmStopDelivery(Stop stop, long createdAt) {
        if (stop == null) {
            throw new IllegalArgumentException("Stop is required.");
        }
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("delivered", 1);
            int updated = database.update(TABLE_STOPS, values, "id = ?",
                    new String[]{Long.toString(stop.id)});
            if (updated != 1) {
                throw new IllegalStateException("The selected stop no longer exists.");
            }
            addOperationEvent(
                    "delivery_confirmed",
                    "Entrega confirmada · " + stop.name,
                    "Confirmada localmente por el operador.",
                    stop.latitude,
                    stop.longitude,
                    createdAt
            );
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    public void removeStop(long stopId) {
        getWritableDatabase().delete(TABLE_STOPS, "id = ?", new String[]{Long.toString(stopId)});
    }

    public void resetRouteForNewTrip() {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            database.execSQL("UPDATE " + TABLE_STOPS
                    + " SET inside = 0, visited = 0, delivered = 0");
            database.delete(TABLE_ROUTE_STATE, null, null);
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    public void setRouteOrigin(long tripId, double latitude, double longitude) {
        if (tripId <= 0 || !isValidCoordinate(latitude, longitude)) {
            throw new IllegalArgumentException("Route origin is invalid.");
        }
        ContentValues values = new ContentValues();
        values.put("id", 1);
        values.put("trip_id", tripId);
        values.put("origin_latitude", latitude);
        values.put("origin_longitude", longitude);
        values.put("deviation_active", 0);
        getWritableDatabase().insertWithOnConflict(
                TABLE_ROUTE_STATE,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    public RouteOrigin getRouteOrigin(long tripId) {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_ROUTE_STATE,
                new String[]{"trip_id", "origin_latitude", "origin_longitude"},
                "id = 1",
                null,
                null,
                null,
                null
        )) {
            if (!cursor.moveToFirst() || cursor.getLong(0) != tripId) {
                return null;
            }
            return new RouteOrigin(cursor.getDouble(1), cursor.getDouble(2));
        }
    }

    public boolean isRouteDeviationActive(long tripId) {
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_ROUTE_STATE,
                new String[]{"trip_id", "deviation_active"},
                "id = 1",
                null,
                null,
                null,
                null
        )) {
            return cursor.moveToFirst()
                    && cursor.getLong(0) == tripId
                    && cursor.getInt(1) != 0;
        }
    }

    public void setRouteDeviationActive(long tripId, boolean active) {
        ContentValues values = new ContentValues();
        values.put("deviation_active", active ? 1 : 0);
        getWritableDatabase().update(
                TABLE_ROUTE_STATE,
                values,
                "id = 1 AND trip_id = ?",
                new String[]{Long.toString(tripId)}
        );
    }

    public Map<String, Boolean> getChecklist(long tripId) {
        Map<String, Boolean> checklist = new LinkedHashMap<>();
        for (String item : CHECKLIST_ITEMS) {
            checklist.put(item, false);
        }
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_CHECKLIST,
                new String[]{"item_id", "checked"},
                "trip_id = ?",
                new String[]{Long.toString(tripId)},
                null,
                null,
                null
        )) {
            while (cursor.moveToNext()) {
                if (checklist.containsKey(cursor.getString(0))) {
                    checklist.put(cursor.getString(0), cursor.getInt(1) != 0);
                }
            }
        }
        return checklist;
    }

    public void setChecklistItem(long tripId, String itemId, boolean checked) {
        if (tripId <= 0 || !checklistItemExists(itemId)) {
            throw new IllegalArgumentException("Checklist item is invalid.");
        }
        ContentValues values = new ContentValues();
        values.put("trip_id", tripId);
        values.put("item_id", itemId);
        values.put("checked", checked ? 1 : 0);
        values.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(
                TABLE_CHECKLIST,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    public long addIncident(
            String type,
            String description,
            double latitude,
            double longitude,
            long createdAt
    ) {
        String normalizedType = type == null ? "" : type.trim();
        String normalizedDescription = description == null ? "" : description.trim();
        boolean hasLocation = isValidCoordinate(latitude, longitude);
        boolean locationMissing = Double.isNaN(latitude) && Double.isNaN(longitude);
        if (normalizedType.isEmpty()
                || normalizedDescription.isEmpty()
                || (!hasLocation && !locationMissing)) {
            throw new IllegalArgumentException("Incident details are invalid.");
        }
        ContentValues values = new ContentValues();
        values.put("type", normalizedType);
        values.put("description", normalizedDescription);
        if (hasLocation) {
            values.put("latitude", latitude);
            values.put("longitude", longitude);
        } else {
            values.putNull("latitude");
            values.putNull("longitude");
        }
        values.put("created_at", createdAt);
        return getWritableDatabase().insertOrThrow(TABLE_INCIDENTS, null, values);
    }

    public List<Incident> getIncidents(int limit) {
        List<Incident> incidents = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_INCIDENTS,
                new String[]{
                        "id", "type", "description", "latitude",
                        "longitude", "created_at", "resolved"
                },
                null,
                null,
                null,
                null,
                "created_at DESC",
                Integer.toString(Math.max(1, limit))
        )) {
            while (cursor.moveToNext()) {
                incidents.add(new Incident(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.isNull(3) ? 0d : cursor.getDouble(3),
                        cursor.isNull(4) ? 0d : cursor.getDouble(4),
                        cursor.getLong(5),
                        cursor.getInt(6) != 0,
                        !cursor.isNull(3) && !cursor.isNull(4)
                ));
            }
        }
        return incidents;
    }

    public void resolveIncident(long incidentId) {
        ContentValues values = new ContentValues();
        values.put("resolved", 1);
        getWritableDatabase().update(TABLE_INCIDENTS, values, "id = ?",
                new String[]{Long.toString(incidentId)});
    }

    public long addOperationEvent(
            String type,
            String title,
            String detail,
            double latitude,
            double longitude,
            long createdAt
    ) {
        boolean hasLocation = isValidCoordinate(latitude, longitude);
        boolean locationMissing = Double.isNaN(latitude) && Double.isNaN(longitude);
        if (type == null || type.trim().isEmpty()
                || title == null || title.trim().isEmpty()
                || detail == null
                || (!hasLocation && !locationMissing)) {
            throw new IllegalArgumentException("Operation event details are invalid.");
        }
        ContentValues values = new ContentValues();
        values.put("type", type.trim());
        values.put("title", title.trim());
        values.put("detail", detail);
        if (hasLocation) {
            values.put("latitude", latitude);
            values.put("longitude", longitude);
        } else {
            values.putNull("latitude");
            values.putNull("longitude");
        }
        values.put("created_at", createdAt);
        return getWritableDatabase().insertOrThrow(TABLE_EVENTS, null, values);
    }

    public List<OperationEvent> getOperationEvents(int limit) {
        return queryOperationEvents(null, null, "created_at DESC", limit);
    }

    public List<OperationEvent> getTripEvents(int limit) {
        return queryOperationEvents(
                "type IN (?, ?)",
                new String[]{"trip_started", "trip_finished"},
                "id DESC",
                limit
        );
    }

    public List<OperationEvent> getPendingOperationEvents(int limit) {
        return queryOperationEvents("synced = 0", null, "id ASC", limit);
    }

    private List<OperationEvent> queryOperationEvents(
            String selection,
            String[] selectionArgs,
            String orderBy,
            int limit
    ) {
        List<OperationEvent> events = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_EVENTS,
                new String[]{
                        "id", "type", "title", "detail",
                        "latitude", "longitude", "created_at", "synced"
                },
                selection,
                selectionArgs,
                null,
                null,
                orderBy,
                Integer.toString(Math.max(1, limit))
        )) {
            while (cursor.moveToNext()) {
                events.add(new OperationEvent(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.isNull(4) ? 0d : cursor.getDouble(4),
                        cursor.isNull(5) ? 0d : cursor.getDouble(5),
                        cursor.getLong(6),
                        cursor.getInt(7) != 0,
                        !cursor.isNull(4) && !cursor.isNull(5)
                ));
            }
        }
        return events;
    }

    public int getOperationEventCount(String type) {
        if (type == null || type.trim().isEmpty()) {
            throw new IllegalArgumentException("Operation event type cannot be empty.");
        }
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_EVENTS + " WHERE type = ?",
                new String[]{type.trim()}
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    public int getOperationEventCountBetween(long startInclusive, long endExclusive) {
        if (endExclusive <= startInclusive) {
            throw new IllegalArgumentException("Operation event time range is invalid.");
        }
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_EVENTS
                        + " WHERE created_at >= ? AND created_at < ?",
                new String[]{
                        Long.toString(startInclusive),
                        Long.toString(endExclusive)
                }
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    public int getIncidentCount(boolean resolved) {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_INCIDENTS + " WHERE resolved = ?",
                new String[]{resolved ? "1" : "0"}
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    public void markOperationEventSynced(long eventId) {
        ContentValues values = new ContentValues();
        values.put("synced", 1);
        getWritableDatabase().update(TABLE_EVENTS, values, "id = ?",
                new String[]{Long.toString(eventId)});
    }

    public int getPendingOperationEventCount() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_EVENTS + " WHERE synced = 0",
                null
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    private boolean checklistItemExists(String itemId) {
        if (itemId == null) {
            return false;
        }
        for (String item : CHECKLIST_ITEMS) {
            if (item.equals(itemId)) {
                return true;
            }
        }
        return false;
    }

    private boolean isValidCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && latitude >= -90
                && latitude <= 90
                && longitude >= -180
                && longitude <= 180;
    }
}
