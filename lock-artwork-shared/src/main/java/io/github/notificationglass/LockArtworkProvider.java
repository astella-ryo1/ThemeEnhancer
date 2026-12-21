package io.github.notificationglass;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.AtomicFile;
import android.util.Log;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public final class LockArtworkProvider extends ContentProvider {
    static final String LOGO = "logo";
    static final String PHONE = "phone";
    static final String FREE_IMAGE = "free_image";
    static final String UPLOAD = "upload";
    static final String FLAGS = "flags";
    static final String DISPLAY_FLAGS = "display_flags";
    static final String ACTIVE_LOGO = "active_logo";
    static final String OPTIONS = "options";
    static final int SHOW_LOGO = 2;
    static final int SHOW_PHONE = 4;
    static final int CUSTOM_PHONE = 8;
    static final int SIGNATURE = 16;
    static final int FLAT_PHONE_ART = 32;
    private static final int LEGACY_ENABLED = 1;
    private static final String IMPORTED = "imported_from_main";
    static final int LOGO_WIDTH = 447;
    static final int LOGO_HEIGHT = 120;
    static final int PHONE_WIDTH = 216;
    static final int PHONE_HEIGHT = 480;
    static final int FREE_IMAGE_SIZE = 480;
    static final List<String> BRANDS = List.of("Apple", "Samsung", "HUAWEI", "Xiaomi", "vivo",
            "HONOR", "Redmi", "OnePlus", "realme", "iQOO");

    static SharedPreferences preferences(Context context) {
        SharedPreferences preferences = context.createDeviceProtectedStorageContext()
                .getSharedPreferences("lock_artwork", Context.MODE_PRIVATE);
        if (LockArtworkOwner.STANDALONE_PACKAGE.equals(context.getPackageName())
                && !preferences.getBoolean(IMPORTED, false)) {
            importFromMain(context, preferences);
        }
        return preferences;
    }

    private static synchronized void importFromMain(Context context, SharedPreferences preferences) {
        if (preferences.getBoolean(IMPORTED, false)) {
            return;
        }
        SharedPreferences.Editor edit = preferences.edit().putBoolean(IMPORTED, true);
        if (preferences.contains(DISPLAY_FLAGS) || preferences.contains(ACTIVE_LOGO)) {
            edit.commit();
            return;
        }
        long caller = Binder.clearCallingIdentity();
        try {
            if (LockArtworkOwner.isInstalled(context, LockArtworkOwner.MAIN_PACKAGE)) {
                Uri source = LockArtworkOwner.uri(LockArtworkOwner.MAIN_PACKAGE);
                ContentResolver resolver = context.getContentResolver();
                Bundle prior = resolver != null ? resolver.call(source, OPTIONS, null, null) : null;
                if (prior != null) {
                    int selected = prior.getInt(FLAGS) & (SHOW_LOGO | SHOW_PHONE | CUSTOM_PHONE | FLAT_PHONE_ART);
                    String logo = prior.getString(LOGO, "");
                    if (logo == null) {
                        logo = "";
                    }
                    if (UPLOAD.equals(logo) && !copyCrop(context, resolver, source, LOGO, LOGO_WIDTH, LOGO_HEIGHT)) {
                        logo = "";
                    }
                    boolean flat = (selected & FLAT_PHONE_ART) != 0;
                    if ((selected & CUSTOM_PHONE) != 0 && !copyCrop(context, resolver, source,
                            flat ? FREE_IMAGE : PHONE, flat ? FREE_IMAGE_SIZE : PHONE_WIDTH,
                            flat ? FREE_IMAGE_SIZE : PHONE_HEIGHT)) {
                        selected &= ~(CUSTOM_PHONE | FLAT_PHONE_ART);
                    }
                    edit.putInt(DISPLAY_FLAGS, selected).putString(ACTIVE_LOGO, logo);
                }
            }
        } catch (RuntimeException unavailable) {
            Log.w("LockArtwork", "Could not import artwork from the main module", unavailable);
        } finally {
            Binder.restoreCallingIdentity(caller);
        }
        edit.commit();
    }

    private static boolean copyCrop(Context context, ContentResolver resolver, Uri source, String slot,
            int width, int height) {
        if (context == null || resolver == null || source == null || slot == null || width <= 0 || height <= 0) {
            return false;
        }
        AtomicFile target = new AtomicFile(artwork(context, slot));
        FileOutputStream output = null;
        try (InputStream input = resolver.openInputStream(Uri.withAppendedPath(source, slot))) {
            if (input == null) {
                return false;
            }
            byte[] png = input.readNBytes(2 * 1024 * 1024 + 1);
            if (png.length == 0 || png.length > 2 * 1024 * 1024) {
                return false;
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(png, 0, png.length, bounds);
            if (bounds.outWidth != width || bounds.outHeight != height) {
                return false;
            }
            output = target.startWrite();
            output.write(png);
            target.finishWrite(output);
            output = null;
            return true;
        } catch (IOException | RuntimeException unavailable) {
            if (output != null) {
                target.failWrite(output);
            }
            Log.w("LockArtwork", "Could not import " + slot, unavailable);
            return false;
        }
    }

    static File artwork(Context context, String slot) {
        return new File(context.createDeviceProtectedStorageContext().getFilesDir(), "lock-" + slot + ".png");
    }

    static int flags(SharedPreferences preferences) {
        int legacy = preferences.getInt(FLAGS, 0);
        // Versions before 0.19.1 stored hide bits under a shared artwork switch.
        int initial = (legacy & LEGACY_ENABLED) != 0
                ? (legacy & (CUSTOM_PHONE | SIGNATURE)) | ((~legacy) & (SHOW_LOGO | SHOW_PHONE))
                : SHOW_LOGO | SHOW_PHONE | (legacy & SIGNATURE);
        return preferences.getInt(DISPLAY_FLAGS, initial);
    }

    static String activeLogo(SharedPreferences preferences) {
        String legacy = (preferences.getInt(FLAGS, 0) & LEGACY_ENABLED) != 0
                ? preferences.getString(LOGO, "") : "";
        return preferences.getString(ACTIVE_LOGO, legacy);
    }

    static boolean save(Context context, SharedPreferences.Editor edit) {
        if (!edit.commit()) {
            return false;
        }
        context.getContentResolver().notifyChange(LockArtworkOwner.uri(context.getPackageName()), null, 0);
        return true;
    }

    @Override public boolean onCreate() { return true; }

    private Context requireArtworkReader() {
        Context context = getContext();
        if (context == null) {
            throw new SecurityException("Lock artwork reader is not authorized");
        }
        ApplicationInfo appInfo = context.getApplicationInfo();
        PackageManager packages = context.getPackageManager();
        if (appInfo == null || packages == null) {
            throw new SecurityException("Lock artwork reader is not authorized");
        }
        int uid = Binder.getCallingUid();
        if (uid == appInfo.uid) {
            return context;
        }
        String caller = getCallingPackage();
        try {
            if (LockArtworkOwner.SYSTEM_UI.equals(caller)
                    && packages.getPackageUid(caller, 0) == uid) {
                return context;
            }
            if (LockArtworkOwner.MAIN_PACKAGE.equals(context.getPackageName())
                    && LockArtworkOwner.STANDALONE_PACKAGE.equals(caller)
                    && packages.getPackageUid(caller, 0) == uid
                    && packages.checkSignatures(appInfo.uid, uid) == PackageManager.SIGNATURE_MATCH) {
                return context;
            }
        } catch (PackageManager.NameNotFoundException unavailable) {
            // Access stays denied if the calling package cannot be identified.
        }
        throw new SecurityException("Lock artwork reader is not authorized");
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context context = requireArtworkReader();
        if (!OPTIONS.equals(method)) {
            return super.call(method, arg, extras);
        }
        SharedPreferences preferences = preferences(context);
        Bundle values = new Bundle();
        values.putInt(FLAGS, flags(preferences));
        values.putString(LOGO, activeLogo(preferences));
        return values;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context context = requireArtworkReader();
        if (uri == null || !"r".equals(mode)) {
            throw new FileNotFoundException();
        }
        List<String> segments = uri.getPathSegments();
        String slot = uri.getLastPathSegment();
        if (segments == null || segments.size() != 1
                || (!LOGO.equals(slot) && !PHONE.equals(slot) && !FREE_IMAGE.equals(slot))) {
            throw new FileNotFoundException();
        }
        return ParcelFileDescriptor.open(artwork(context, slot), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/png"; }
    @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        throw new UnsupportedOperationException();
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
