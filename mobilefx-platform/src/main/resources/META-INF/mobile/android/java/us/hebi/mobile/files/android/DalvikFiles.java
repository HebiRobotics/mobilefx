package us.hebi.mobile.files.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.ext.SdkExtensions;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import android.webkit.MimeTypeMap;
import us.hebi.mobile.platform.android.MobileHost;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The Android API calls of MobileFiles, called by the image through JNI (mobile_files.c). They open the share sheet,
 * the document picker, and the photo picker.
 * <p>
 * Since Android 7 the receivers of a share cannot read file URIs, so this class is also the content provider that gives
 * them a content URI for each shared file in the data directory of the app. The app does not include the FileProvider
 * of the support library. The provider is not exported, so the receivers get a read grant for each URI. It is declared
 * in files.xml.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikFiles extends ContentProvider {

    static boolean isAvailable(Context context) {
        return context.getPackageManager().resolveContentProvider(context.getPackageName() + AUTHORITY_SUFFIX, 0) != null;
    }

    // Without an activity the app is in the background, and since Android 10 it cannot start an activity from there
    static void share(String[] paths, String subject) {
        Activity activity = MobileHost.getCurrentActivity();
        if (activity == null) {
            Log.e(TAG, "no activity to share from");
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        String type = null;
        for (String path : paths) {
            uris.add(new Uri.Builder().scheme("content").authority(activity.getPackageName() + AUTHORITY_SUFFIX).path(path).build());
            String fileType = getMimeType(path);
            type = type == null || type.equals(fileType) ? fileType : "*/*";
        }
        Intent send = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        if (uris.size() == 1) {
            send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        send.setType(type);
        if (!subject.isEmpty()) {
            send.putExtra(Intent.EXTRA_SUBJECT, subject);
        }

        // the read grant covers the URIs in the clip data, which the chooser passes on
        ClipData clip = ClipData.newRawUri(null, uris.get(0));
        for (int i = 1; i < uris.size(); i++) {
            clip.addItem(new ClipData.Item(uris.get(i)));
        }
        send.setClipData(clip);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(Intent.createChooser(send, null));
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no share sheet", e);
        }
    }

    static void shareText(String text, String subject) {
        Activity activity = MobileHost.getCurrentActivity();
        if (activity == null) {
            Log.e(TAG, "no activity to share from");
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        if (!subject.isEmpty()) {
            send.putExtra(Intent.EXTRA_SUBJECT, subject);
        }
        try {
            activity.startActivity(Intent.createChooser(send, null));
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no share sheet", e);
        }
    }

    /**
     * Every document is offered, since providers such as Downloads, Drive, and mail report an
     * extension without a registered type as octet-stream, and a type filter would hide those
     *
     * @return false without an activity in front. In that case nativePickDone is not called
     */
    static boolean pick(Context context, String directory, String[] extensions, long request) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        return startPick(context, pick, new File(directory), new HashSet<>(Arrays.asList(extensions)), Integer.MAX_VALUE, request);
    }

    /**
     * Uses the photo picker of the system on Android 13 and later, and on Android 11 and 12 with the system update that
     * adds it. Otherwise uses the document picker for images, which cannot limit the count, so only the first maxCount
     * are copied. GET_CONTENT is not an option, since its grant ends before the copies are done.
     *
     * @return false without an activity in front. In that case nativePickDone is not called
     */
    static boolean pickPhotos(Context context, String directory, int maxCount, long request) {
        Intent pick;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                || Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2) {
            pick = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            if (maxCount > 1) { // the picker takes no limit of 1
                pick.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, Math.min(maxCount, MediaStore.getPickImagesMaxLimit()));
            }
        } else {
            pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*")
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, maxCount > 1);
        }
        return startPick(context, pick, new File(directory), Collections.<String>emptySet(), maxCount, request);
    }

    private static boolean startPick(final Context context, Intent pick, final File target, final Set<String> wanted,
                                     final int maxCount, final long request) {
        return MobileHost.startForResult(pick, new MobileHost.ActivityResultListener() {
            @Override
            public void onResult(int resultCode, Intent data) {
                final List<Uri> uris = new ArrayList<>();
                if (resultCode == Activity.RESULT_OK && data != null) {
                    ClipData clip = data.getClipData();
                    if (clip != null) {
                        for (int i = 0; i < clip.getItemCount(); i++) {
                            uris.add(clip.getItemAt(i).getUri());
                        }
                    } else if (data.getData() != null) {
                        uris.add(data.getData());
                    }
                }
                if (uris.size() > maxCount) {
                    Log.i(TAG, "copying the first " + maxCount + " of " + uris.size() + " picked");
                    uris.subList(maxCount, uris.size()).clear();
                }
                // The grant ends with the activity that got the result, and that activity finishes after this call
                final ContentResolver resolver = context.getContentResolver();
                for (Uri uri : uris) {
                    try {
                        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (SecurityException e) {
                        Log.w(TAG, "no lasting grant for " + uri + ", a long copy may fail", e);
                    }
                }
                final Handler main = new Handler(Looper.getMainLooper());
                // A document may come from the network
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final List<String> copies = new ArrayList<>();
                        Set<String> names = new HashSet<>();
                        for (int i = 0; i < uris.size(); i++) {
                            File copy = copy(resolver, uris.get(i), target, wanted, i, names);
                            if (copy != null) {
                                copies.add(copy.getAbsolutePath());
                            }
                            try {
                                resolver.releasePersistableUriPermission(uris.get(i), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            } catch (SecurityException e) {
                                // none was taken
                            }
                        }
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                for (String copy : copies) {
                                    nativePicked(request, copy);
                                }
                                nativePickDone(request);
                            }
                        });
                    }
                }, "mobile-files-pick").start();
            }
        });
    }

    // Copies into a hidden file in the directory first, and then replaces any file with the name of the document
    private static File copy(ContentResolver resolver, Uri uri, File directory, Set<String> wanted, int index, Set<String> names) {
        String original = getFileName(resolver, uri, index);
        int dot = original.lastIndexOf('.');
        if (!wanted.isEmpty() && !wanted.contains(dot < 0 ? "" : original.substring(dot + 1).toLowerCase(Locale.ROOT))) {
            Log.i(TAG, "skipped " + original + ", not one of " + wanted);
            return null;
        }
        File staged = new File(directory, "." + UUID.randomUUID() + ".part");
        try (InputStream in = resolver.openInputStream(uri);
             OutputStream out = new FileOutputStream(staged)) {
            byte[] buffer = new byte[64 * 1024];
            for (int n = in.read(buffer); n != -1; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) { // a SecurityException, or no stream at all
            Log.e(TAG, "could not copy " + uri, e);
            staged.delete();
            return null;
        }
        // Two documents with the same name in one pick are both kept, the second as name-1.txt
        String name = original;
        for (int n = 1; !names.add(name); n++) {
            name = dot > 0 ? original.substring(0, dot) + '-' + n + original.substring(dot) : original + '-' + n;
        }
        File copy = new File(directory, name);
        if (copy.exists() && !copy.delete() || !staged.renameTo(copy)) {
            Log.e(TAG, "could not move " + uri + " into " + directory);
            staged.delete();
            return null;
        }
        return copy;
    }

    // The name of the document from the provider. The path of a content URI does not have to end with this name
    private static String getFileName(ContentResolver resolver, Uri uri, int index) {
        String name = null;
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                name = cursor.getString(0);
            }
        } catch (RuntimeException e) {
            // a provider without the column. The copy shows whether it can be read
        }
        return name == null || name.isEmpty() ? "picked-" + index : name.replace('/', '_');
    }

    private static String getMimeType(String path) {
        int dot = path.lastIndexOf('.');
        String extension = dot < 0 ? "" : path.substring(dot + 1).toLowerCase(Locale.ROOT);
        String type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return type == null ? "application/octet-stream" : type;
    }

    // Only files in the data directory of the app. A grant for anything else is a bug
    private File toFile(Uri uri) throws FileNotFoundException {
        try {
            File file = new File(uri.getPath()).getCanonicalFile();
            String root = getContext().getFilesDir().getParentFile().getCanonicalPath() + File.separator;
            if (file.getPath().startsWith(root) && file.isFile()) {
                return file;
            }
        } catch (IOException e) {
            // reported below
        }
        throw new FileNotFoundException("not a shared file: " + uri);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new SecurityException("read only: " + uri);
        }
        return ParcelFileDescriptor.open(toFile(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    // The name and size that mail and the like show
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
        return getMimeType(uri.getPath());
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("read only");
    }

    // Call MobileFiles.onPicked and onPickDone in the image (mobile_files.c), on the main thread
    private static native void nativePicked(long request, String path);

    private static native void nativePickDone(long request);

    private static final String TAG = "mobile-files";

    // the authority of the provider in files.xml is the application id plus this
    private static final String AUTHORITY_SUFFIX = ".mobile.files";

}
