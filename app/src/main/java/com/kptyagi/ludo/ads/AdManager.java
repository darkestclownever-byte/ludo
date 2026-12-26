package com.kptyagi.ludo.ads;

import android.app.Activity;
import android.content.Context;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.kptyagi.ludo.BuildConfig;

/**
 * Google AdMob wiring. Ad unit IDs come from BuildConfig: test IDs in debug builds,
 * the real IDs in release builds (see app/build.gradle).
 */
public final class AdManager {

    private static boolean initialized = false;
    private static InterstitialAd interstitial;
    private static boolean interstitialLoading = false;

    private AdManager() {
    }

    /** Safe to call many times. Starts the Mobile Ads SDK once. */
    public static synchronized void init(Context context) {
        if (initialized) return;
        initialized = true;
        MobileAds.initialize(context.getApplicationContext(), status -> { });
    }

    /** Loads a standard banner into the given view. */
    public static void loadBanner(AdView view) {
        view.setAdUnitId(BuildConfig.BANNER_AD_UNIT_ID);
        view.setAdSize(AdSize.BANNER);
        view.loadAd(new AdRequest.Builder().build());
    }

    /** Preloads the next interstitial so it is ready when a match ends. */
    public static synchronized void preloadInterstitial(Context context) {
        if (interstitial != null || interstitialLoading) return;
        interstitialLoading = true;
        InterstitialAd.load(context.getApplicationContext(),
                BuildConfig.INTERSTITIAL_AD_UNIT_ID,
                new AdRequest.Builder().build(),
                new InterstitialAdLoadCallback() {
                    @Override
                    public void onAdLoaded(InterstitialAd ad) {
                        synchronized (AdManager.class) {
                            interstitial = ad;
                            interstitialLoading = false;
                        }
                    }

                    @Override
                    public void onAdFailedToLoad(LoadAdError error) {
                        synchronized (AdManager.class) {
                            interstitial = null;
                            interstitialLoading = false;
                        }
                    }
                });
    }

    /**
     * Shows an interstitial if one is ready. Returns false when nothing was shown,
     * so the caller can continue straight away.
     */
    public static synchronized boolean showInterstitial(Activity activity, Runnable onClosed) {
        if (interstitial == null || activity.isFinishing()) return false;
        InterstitialAd ad = interstitial;
        interstitial = null;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdDismissedFullScreenContent() {
                onClosed.run();
                preloadInterstitial(activity);
            }

            @Override
            public void onAdFailedToShowFullScreenContent(AdError error) {
                onClosed.run();
                preloadInterstitial(activity);
            }
        });
        ad.show(activity);
        return true;
    }
}
