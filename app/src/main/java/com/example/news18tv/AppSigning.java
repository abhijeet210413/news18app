package com.example.news18tv;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.security.MessageDigest;

/** Computes the SHA-1 of this APK's signing certificate (needed for an Android-restricted API key). */
final class AppSigning {

    private AppSigning() {
    }

    /** Upper-case hex without colons, or "" if it cannot be determined. */
    @SuppressWarnings("deprecation")
    static String sha1Hex(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo info = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo si = info.signingInfo;
                if (si == null) {
                    return "";
                }
                signatures = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
            } else {
                PackageInfo info = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNATURES);
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) {
                return "";
            }
            // Google matches the CURRENT signing certificate: the last entry of the history.
            byte[] digest = MessageDigest.getInstance("SHA-1")
                    .digest(signatures[signatures.length - 1].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02X", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
