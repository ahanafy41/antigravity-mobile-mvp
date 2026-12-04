package com.ahmed.agyhub.mobile.bridge;

import android.location.Location;
import android.location.LocationManager;

public final class LocationProviderHelper {

    private LocationProviderHelper() {
    }

    public static String resolveProvider(LocationManager lm, String requested, boolean fineOk) {
        if ("gps".equals(requested) && fineOk && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            return LocationManager.GPS_PROVIDER;
        }
        if ("network".equals(requested) && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            return LocationManager.NETWORK_PROVIDER;
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER;
        if (fineOk && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER;
        return null;
    }

    public static Location findBestLastKnown(LocationManager lm, boolean fineOk) {
        Location best = null;
        String[] ps = fineOk
                ? new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}
                : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER};
        for (String p : ps) {
            try {
                Location cand = lm.getLastKnownLocation(p);
                if (cand != null && (best == null || cand.getTime() > best.getTime())) best = cand;
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }
}
