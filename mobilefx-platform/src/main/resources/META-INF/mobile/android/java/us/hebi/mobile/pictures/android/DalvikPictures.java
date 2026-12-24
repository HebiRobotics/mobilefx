package us.hebi.mobile.pictures.android;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import us.hebi.mobile.platform.android.MobileHost;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Android API calls of MobilePictures, called by the image through JNI (mobile_pictures.c). They open the camera
 * app for one picture.
 * <p>
 * Since Android 7 a camera app cannot write to a file URI, so this class is also the content provider that gives the
 * camera app a content URI for the file of the picture. The app does not include the FileProvider of the support
 * library. The provider is not exported, so the camera app gets a write grant for that URI, and no other file is
 * served. It is declared in pictures.xml.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikPictures extends ContentProvider {

    // There may still be no camera app. Since Android 11 finding one needs a <queries> entry, which is left to the app
    static boolean isAvailable(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    /**
     * The camera app writes into the file through this provider. If the target is outside of the data
     * directory of the app, the picture is taken in the cache and then moved.
     *
     * @return false when no camera is shown. In that case nativePicture is not called
     */
    static boolean takePicture(final Context context, String path, final long request) {
        final File target = new File(path);
        // one camera at a time
        if (isCameraPermissionMissing(context) || !shown.compareAndSet(0, 1)) {
            return false;
        }
        final boolean served;
        final File captured;
        try {
            served = target.getCanonicalPath().startsWith(getDataRoot(context));
            captured = (served ? target : new File(context.getCacheDir(), "picture-" + UUID.randomUUID() + ".jpg")).getCanonicalFile();
            if (!captured.createNewFile()) {
                throw new IOException(captured + " exists");
            }
        } catch (IOException e) {
            Log.e(TAG, "no file for a picture at " + path, e);
            shown.decrementAndGet();
            return false;
        }
        final Uri uri = new Uri.Builder().scheme("content").authority(context.getPackageName() + AUTHORITY_SUFFIX).path(captured.getPath()).build();
        // older cameras only get the grant through the clip data
        Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        capture.setClipData(ClipData.newRawUri(null, uri));
        writable = captured.getPath();
        boolean started = MobileHost.startForResult(capture, new MobileHost.ActivityResultListener() {
            @Override
            public void onResult(int resultCode, Intent data) {
                writable = null;
                shown.decrementAndGet();
                context.revokeUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                // also a phone without a camera app, which RequestActivity answers as canceled
                if (resultCode != Activity.RESULT_OK || captured.length() == 0) {
                    captured.delete();
                    nativePicture(request, null);
                    return;
                }
                if (served) {
                    nativePicture(request, target.getPath());
                    return;
                }
                final Handler main = new Handler(Looper.getMainLooper());
                // The other directory may be on another volume, where a move is a copy
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final boolean moved = move(captured, target);
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                nativePicture(request, moved ? target.getPath() : null);
                            }
                        });
                    }
                }, "mobile-pictures-move").start();
            }
        });
        if (!started) {
            writable = null;
            shown.decrementAndGet();
            captured.delete();
        }
        return started;
    }

    // If the manifest of the app has the camera permission, e.g., for MobileCamera, and the permission is not granted,
    // Android throws a SecurityException when the capture starts. This would happen in RequestActivity, so check it
    // first
    private static boolean isCameraPermissionMissing(Context context) {
        if (!declaresCameraPermission(context) || context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        Log.e(TAG, "no picture, the app declares " + Manifest.permission.CAMERA + " and it is not granted");
        return true;
    }

    // Whether the manifest of the app has the camera permission. In that case the capture needs it to be granted
    static boolean declaresCameraPermission(Context context) {
        String[] declared;
        try {
            declared = context.getPackageManager().getPackageInfo(context.getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        return declared != null && Arrays.asList(declared).contains(Manifest.permission.CAMERA);
    }

    // Does not overwrite a file that appeared in the meantime
    private static boolean move(File captured, File target) {
        try {
            if (!target.createNewFile()) {
                throw new IOException(target + " exists");
            }
            if (!captured.renameTo(target)) {
                try (InputStream in = new FileInputStream(captured);
                     OutputStream out = new FileOutputStream(target)) {
                    byte[] buffer = new byte[64 * 1024];
                    for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                        out.write(buffer, 0, n);
                    }
                } catch (IOException e) {
                    target.delete();
                    throw e;
                }
                captured.delete();
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "could not move the picture to " + target, e);
            captured.delete();
            return false;
        }
    }

    private static String getDataRoot(Context context) throws IOException {
        return context.getFilesDir().getParentFile().getCanonicalPath() + File.separator;
    }

    // Only serves the file of the camera that is open. A grant for anything else is a bug
    private static File toFile(Uri uri) throws FileNotFoundException {
        try {
            File file = new File(uri.getPath()).getCanonicalFile();
            if (file.getPath().equals(writable) && file.isFile()) {
                return file;
            }
        } catch (IOException e) {
            // reported below
        }
        throw new FileNotFoundException("not the picture of a camera that is up: " + uri);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    // Allows any mode that the camera asks for, since the file only exists for this picture
    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(toFile(uri), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = toFile(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        if (projection == null) {
            projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        }
        ArrayList<String> columns = new ArrayList<>();
        ArrayList<Object> values = new ArrayList<>();
        for (String column : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) {
                columns.add(column);
                values.add(file.getName());
            } else if (OpenableColumns.SIZE.equals(column)) {
                columns.add(column);
                values.add(file.length());
            }
        }
        MatrixCursor cursor = new MatrixCursor(columns.toArray(new String[0]), 1);
        cursor.addRow(values.toArray());
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "image/jpeg";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("one picture only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("one picture only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("one picture only");
    }

    // Calls MobilePictures.onPicture in the image (mobile_pictures.c), on the main thread. A null path means no picture
    private static native void nativePicture(long request, String path);

    private static final String TAG = "mobile-pictures";

    // the authority of the provider in pictures.xml is the application id plus this
    private static final String AUTHORITY_SUFFIX = ".mobile.pictures";

    // cameras that are up, one at most
    private static final AtomicInteger shown = new AtomicInteger();

    // canonical path of the file the camera is writing, the only one the provider serves
    private static volatile String writable;

}
