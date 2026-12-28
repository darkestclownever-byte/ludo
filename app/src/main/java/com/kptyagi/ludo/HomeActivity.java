package com.kptyagi.ludo;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.ads.AdView;
import com.kptyagi.ludo.ads.AdManager;
import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

/**
 * Main menu after sign-in: Online Battle, Offline Battle, Stats, Profile, Shop.
 */
public class HomeActivity extends AppCompatActivity {

    private AdView adBanner;
    private StorageManager storage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        storage = new StorageManager(this);

        AuthManager.Account acct = new AuthManager(this).getCurrentAccount();
        String name = acct != null ? acct.greetingName() : "Player";
        ((TextView) findViewById(R.id.tv_home_greeting)).setText("Hi, " + name);

        findViewById(R.id.btn_home_online).setOnClickListener(v ->
                startActivity(new Intent(this, LobbyActivity.class)));
        findViewById(R.id.btn_home_offline).setOnClickListener(v ->
                startActivity(new Intent(this, MainActivity.class)));
        findViewById(R.id.btn_home_stats).setOnClickListener(v ->
                startActivity(new Intent(this, StatsActivity.class)));
        findViewById(R.id.btn_home_profile).setOnClickListener(v ->
                startActivity(new Intent(this, ProfileActivity.class)));
        findViewById(R.id.btn_home_shop).setOnClickListener(v ->
                startActivity(new Intent(this, ShopActivity.class)));

        adBanner = findViewById(R.id.ad_banner);
        AdManager.init(this);
        AdManager.loadBanner(adBanner);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adBanner != null) adBanner.resume();
        applyTheme();
    }

    @Override
    protected void onPause() {
        if (adBanner != null) adBanner.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (adBanner != null) adBanner.destroy();
        super.onDestroy();
    }

    private void applyTheme() {
        UserPreferences prefs = storage.loadPreferences();
        boolean emerald = prefs.theme == TableTheme.EMERALD;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.home_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        ((TextView) findViewById(R.id.tv_home_greeting)).setTextColor(muted);
        for (int id : new int[]{R.id.btn_home_offline, R.id.btn_home_stats,
                R.id.btn_home_profile, R.id.btn_home_shop}) {
            Button b = findViewById(id);
            b.setBackgroundResource(cardRes);
            b.setTextColor(ink);
        }
    }
}
