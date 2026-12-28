package com.kptyagi.ludo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.cloud.Friends;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

/** Account details, friend code, theme and sound settings, and sign out. */
public class ProfileActivity extends AppCompatActivity {

    private StorageManager storage;
    private UserPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        storage = new StorageManager(this);

        findViewById(R.id.btn_profile_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_profile_theme).setOnClickListener(v -> {
            prefs.theme = prefs.theme == TableTheme.EMERALD ? TableTheme.DAYLIGHT : TableTheme.EMERALD;
            storage.savePreferences(prefs);
            recreate();
        });
        findViewById(R.id.btn_profile_sound).setOnClickListener(v -> {
            prefs.soundEnabled = !prefs.soundEnabled;
            storage.savePreferences(prefs);
            renderSettings();
        });
        findViewById(R.id.btn_profile_signout).setOnClickListener(v -> {
            new AuthManager(this).signOut();
            Intent login = new Intent(this, LoginActivity.class);
            login.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(login);
            finish();
        });

        prefs = storage.loadPreferences();
        applyTheme();
        renderAccount();
        renderSettings();
    }

    private void renderAccount() {
        AuthManager.Account acct = new AuthManager(this).getCurrentAccount();
        TextView name = findViewById(R.id.tv_profile_name);
        TextView provider = findViewById(R.id.tv_profile_provider);
        TextView email = findViewById(R.id.tv_profile_email);
        TextView code = findViewById(R.id.tv_profile_code);

        if (acct == null) {
            name.setText("Guest");
            provider.setText("Not signed in");
            email.setVisibility(View.GONE);
            code.setText("—");
            return;
        }
        name.setText(acct.greetingName());
        switch (acct.provider) {
            case GOOGLE:
                provider.setText("Google account · synced");
                break;
            case EMAIL:
                provider.setText("Email account · stored on this device");
                break;
            default:
                provider.setText("Guest · stored on this device");
                break;
        }
        if (acct.email != null && !acct.email.isEmpty()) {
            email.setText(acct.email);
            email.setVisibility(View.VISIBLE);
        } else {
            email.setVisibility(View.GONE);
        }

        if (Friends.isLinked()) {
            code.setText("Loading…");
            Friends.ensureProfile((c, ok) -> runOnUiThread(() ->
                    code.setText(ok && c != null ? c : "Unavailable")));
        } else {
            code.setText("Sign in with Google to get a friend code");
            code.setTextSize(14);
        }
    }

    private void renderSettings() {
        Button theme = findViewById(R.id.btn_profile_theme);
        theme.setText("Theme: " + (prefs.theme == TableTheme.EMERALD ? "Emerald" : "Daylight"));
        Button sound = findViewById(R.id.btn_profile_sound);
        sound.setText("Sound: " + (prefs.soundEnabled ? "On" : "Off"));
    }

    private void applyTheme() {
        boolean emerald = prefs.theme == TableTheme.EMERALD;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.profile_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        for (int id : new int[]{R.id.card_profile_identity, R.id.card_profile_code,
                R.id.card_profile_settings}) {
            findViewById(id).setBackgroundResource(cardRes);
        }
        ((TextView) findViewById(R.id.tv_profile_title)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_profile_name)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_profile_provider)).setTextColor(muted);
        ((TextView) findViewById(R.id.tv_profile_email)).setTextColor(muted);
        ((TextView) findViewById(R.id.tv_profile_code_label)).setTextColor(muted);
        ((TextView) findViewById(R.id.tv_profile_code)).setTextColor(0xFFE5A50A);
        for (int id : new int[]{R.id.btn_profile_back, R.id.btn_profile_theme, R.id.btn_profile_sound}) {
            Button b = findViewById(id);
            b.setBackgroundResource(cardRes);
            b.setTextColor(ink);
        }
    }
}
