package io.klob.wallpapers.bridge;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Bundle;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.WearableListenerService;
import io.klob.wallpapers.poly.Poly;

/** A stateless Wear Data Layer endpoint. No microphone, storage, timers or network socket. */
public final class PolyLinkService extends WearableListenerService {
    private static final String WATCH_CERT = "d8a94336f5129297407d7f9871a882bb646a4b1ecdd83fd79a08252573620360";

    @Override public Task<byte[]> onRequest(String nodeId, String path, byte[] request) {
        if (!Poly.PATH.equals(path) || (request.length != 0 && request.length != 6)) return null;
        try {
            return Tasks.forResult(exchange(this, request));
        } catch (RuntimeException e) {
            return Tasks.forException(e);
        }
    }

    static byte[] exchange(Context context, byte[] request) {
        PackageManager pm = context.getPackageManager();
        ProviderInfo provider = pm.resolveContentProvider(Poly.AUTHORITY, 0);
        if (provider == null || !Poly.WATCH.equals(provider.packageName)
                || !pm.hasSigningCertificate(Poly.WATCH, Poly.digest(WATCH_CERT), PackageManager.CERT_INPUT_SHA256)) {
            return new byte[0];
        }
        Bundle extras = new Bundle();
        extras.putByteArray("request", request);
        Bundle reply = context.getContentResolver().call(Poly.AUTHORITY, Poly.PATH, null, extras);
        if (reply == null || reply.getByteArray("status") == null) return new byte[0];
        return reply.getByteArray("status");
    }
}
