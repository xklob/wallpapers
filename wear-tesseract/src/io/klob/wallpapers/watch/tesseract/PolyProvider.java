package io.klob.wallpapers.watch.tesseract;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import io.klob.wallpapers.poly.Poly;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Local IPC only. The renderer predates the phone app and has a different signing identity. */
public final class PolyProvider extends ContentProvider {
    // SHA-256 of the public rgb geometry live release certificate.
    static final String LINK_CERT = "5b442ce5ae024e46c0a77ab6c5290c2a185c1bdcbafd0de2e0258d7c800ac10b";

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!Poly.CATALOG.equals(getCallingPackage())
                || !getContext().getPackageManager().hasSigningCertificate(Poly.CATALOG,
                Poly.digest(LINK_CERT), PackageManager.CERT_INPUT_SHA256)) {
            throw new SecurityException("Only rgb poly link can access watch settings");
        }
        if (!Poly.PATH.equals(method) || extras == null) throw new IllegalArgumentException();
        byte[] request = extras.getByteArray("request");
        if (request == null || (request.length != 0 && request.length != 6)) {
            throw new IllegalArgumentException("Invalid request");
        }
        // Serialize reads and compare-and-set writes with local gestures and permission changes.
        FutureTask<Bundle> task = new FutureTask<>(() -> {
            Bundle reply = new Bundle();
            reply.putByteArray("status", TesseractActivity.exchange(getContext(), request).encode());
            return reply;
        });
        new Handler(Looper.getMainLooper()).post(task);
        try {
            return task.get(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            task.cancel(false);
            throw new IllegalStateException("Watch unavailable", e);
        }
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] args, String order) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String s, String[] args) { return 0; }
    @Override public int delete(Uri uri, String s, String[] args) { return 0; }
}
