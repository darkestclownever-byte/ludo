package com.kptyagi.ludo;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.google.android.gms.ads.AdView;
import com.kptyagi.ludo.ads.AdManager;
import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.AIDifficulty;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GameRules;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;
import com.kptyagi.ludo.ui.DialogHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Setup & Launcher activity for Ludo with friendzzz.
 */
public class MainActivity extends AppCompatActivity {
    private AdView adBanner;

    private StorageManager storage;
    private List<PlayerConfig> players;
    private GameRules rules;
    private UserPreferences prefs;

    private ScrollView rootScroll;
    private LinearLayout resumeBanner;
    private LinearLayout playersContainer;
    private Switch swQuickMode;
    private Switch swTripleSix;
    private Switch swBlockades;
    private Switch swBonusCapture;
    private Switch swBonusFinish;
    private Switch swTeamMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        storage = new StorageManager(this);
        rules = storage.loadSetupRules();
        players = storage.loadSetupPlayers();
        if (!isValidSeatSet(players, rules.teamMode)) players = GameTypes.defaultPlayerConfigs();
        prefs = storage.loadPreferences();

        rootScroll = findViewById(R.id.setup_root);
        resumeBanner = findViewById(R.id.banner_resume);
        playersContainer = findViewById(R.id.players_container);
        swQuickMode = findViewById(R.id.sw_quick_mode);
        swTripleSix = findViewById(R.id.sw_triple_six);
        swBlockades = findViewById(R.id.sw_blockades);
        swBonusCapture = findViewById(R.id.sw_bonus_capture);
        swBonusFinish = findViewById(R.id.sw_bonus_finish);
        swTeamMode = findViewById(R.id.sw_team_mode);

        bindControls();
        syncRuleSwitches();
        rebuildPlayerRows();
        applyTheme();
        refreshResumeBanner();

        adBanner = findViewById(R.id.ad_banner);
        AdManager.init(this);
        AdManager.loadBanner(adBanner);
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

    @Override
    protected void onResume() {
        super.onResume();
        if (adBanner != null) adBanner.resume();
        prefs = storage.loadPreferences();
        applyTheme();
        refreshResumeBanner();
    }

    private void refreshResumeBanner() {
        resumeBanner.setVisibility(storage.hasSavedGame() ? View.VISIBLE : View.GONE);
    }

    private void bindControls() {
        findViewById(R.id.btn_resume_saved).setOnClickListener(v -> {
            Intent intent = new Intent(this, GameActivity.class);
            intent.putExtra(GameActivity.EXTRA_RESUME, true);
            startActivity(intent);
        });

        findViewById(R.id.btn_discard_saved).setOnClickListener(v -> {
            storage.clearSavedGame();
            refreshResumeBanner();
        });

        findViewById(R.id.btn_preset_1v3).setOnClickListener(v -> applyPreset("1v3"));
        findViewById(R.id.btn_preset_2p).setOnClickListener(v -> applyPreset("2p"));
        findViewById(R.id.btn_preset_4p).setOnClickListener(v -> applyPreset("4p"));
        findViewById(R.id.btn_preset_blitz).setOnClickListener(v -> applyPreset("blitz"));

        findViewById(R.id.btn_setup_theme).setOnClickListener(v -> {
            prefs.theme = (prefs.theme == TableTheme.DAYLIGHT) ? TableTheme.EMERALD : TableTheme.DAYLIGHT;
            storage.savePreferences(prefs);
            applyTheme();
            rebuildPlayerRows();
        });

        // Home screen now owns Online / Stats / Sign out; keep views (IDs unchanged) but hide them here.
        findViewById(R.id.btn_online_battle).setVisibility(View.GONE);
        findViewById(R.id.btn_sign_out).setVisibility(View.GONE);
        findViewById(R.id.btn_stats).setVisibility(View.GONE);

        findViewById(R.id.btn_online_battle).setOnClickListener(v ->
                startActivity(new Intent(this, LobbyActivity.class)));

        findViewById(R.id.btn_sign_out).setOnClickListener(v -> {
            new AuthManager(this).signOut();
            Intent login = new Intent(this, LoginActivity.class);
            login.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(login);
            finish();
        });

        findViewById(R.id.btn_stats).setOnClickListener(v ->
                startActivity(new Intent(this, StatsActivity.class)));

        // Rules card is hidden until the Rules button is tapped; long-press opens the guide dialog.
        findViewById(R.id.btn_setup_guide).setOnClickListener(v -> {
            View card = findViewById(R.id.card_rules);
            card.setVisibility(card.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        findViewById(R.id.btn_setup_guide).setOnLongClickListener(v -> {
            DialogHelper.showGuideDialog(this, prefs, storage.loadStats(), new DialogHelper.SettingsCallback() {
                @Override
                public void onPrefsChanged(UserPreferences updated) {
                    prefs = updated;
                    storage.savePreferences(prefs);
                    applyTheme();
                    rebuildPlayerRows();
                }

                @Override
                public void onResetStats() {
                    storage.resetStats();
                }
            });
            return true;
        });

        swQuickMode.setOnCheckedChangeListener((b, checked) -> {
            rules.mode = checked ? BoardMode.QUICK : BoardMode.CLASSIC;
            storage.saveSetupRules(rules);
        });
        swTripleSix.setOnCheckedChangeListener((b, checked) -> {
            rules.tripleSixForfeit = checked;
            storage.saveSetupRules(rules);
        });
        swBlockades.setOnCheckedChangeListener((b, checked) -> {
            rules.enableBlockades = checked;
            storage.saveSetupRules(rules);
        });
        swBonusCapture.setOnCheckedChangeListener((b, checked) -> {
            rules.bonusOnCapture = checked;
            storage.saveSetupRules(rules);
        });
        swTeamMode.setOnCheckedChangeListener((b, checked) -> {
            rules.teamMode = checked;
            if (checked) applyPreset("4p"); // Friend Battle always uses all four seats
            storage.saveSetupRules(rules);
        });
        swBonusFinish.setOnCheckedChangeListener((b, checked) -> {
            rules.bonusOnFinish = checked;
            storage.saveSetupRules(rules);
        });

        findViewById(R.id.btn_start_match).setOnClickListener(v -> {
            storage.saveSetupPlayers(players);
            storage.saveSetupRules(rules);
            Intent intent = new Intent(this, GameActivity.class);
            intent.putExtra(GameActivity.EXTRA_RESUME, false);
            startActivity(intent);
        });
    }

    private void syncRuleSwitches() {
        swQuickMode.setChecked(rules.mode == BoardMode.QUICK);
        swTripleSix.setChecked(rules.tripleSixForfeit);
        swBlockades.setChecked(rules.enableBlockades);
        swBonusCapture.setChecked(rules.bonusOnCapture);
        swBonusFinish.setChecked(rules.bonusOnFinish);
        swTeamMode.setChecked(rules.teamMode);
    }

    private void applyPreset(String preset) {
        if ("1v3".equals(preset)) {
            players = GameTypes.defaultPlayerConfigs();
            rules.mode = BoardMode.CLASSIC;
        } else if ("2p".equals(preset)) {
            players.set(0, new PlayerConfig(PlayerColor.RED, "Player 1", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            players.set(1, new PlayerConfig(PlayerColor.GREEN, "Green", PlayerKind.AI, AIDifficulty.MEDIUM, false));
            players.set(2, new PlayerConfig(PlayerColor.YELLOW, "Gold", PlayerKind.AI, AIDifficulty.MEDIUM, false));
            players.set(3, new PlayerConfig(PlayerColor.BLUE, "Player 2", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            rules.mode = BoardMode.CLASSIC;
        } else if ("4p".equals(preset)) {
            players.set(0, new PlayerConfig(PlayerColor.RED, "Red", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            players.set(1, new PlayerConfig(PlayerColor.GREEN, "Green", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            players.set(2, new PlayerConfig(PlayerColor.YELLOW, "Gold", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            players.set(3, new PlayerConfig(PlayerColor.BLUE, "Blue", PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));
            rules.mode = BoardMode.CLASSIC;
        } else {
            players = GameTypes.defaultPlayerConfigs();
            rules.mode = BoardMode.QUICK;
        }
        storage.saveSetupPlayers(players);
        storage.saveSetupRules(rules);
        syncRuleSwitches();
        rebuildPlayerRows();
    }

    /**
     * 2 players must sit in opposite (cross) houses: Red-Blue or Green-Yellow.
     * Side-by-side pairs are not allowed. 3 or 4 players have no such limit.
     */
    static boolean isValidSeatSet(List<PlayerConfig> list, boolean teamMode) {
        List<Integer> seats = new ArrayList<>();
        for (int i = 0; i < PlayerColor.ORDER.length; i++) {
            for (PlayerConfig p : list) {
                if (p.color == PlayerColor.ORDER[i] && p.enabled) seats.add(i);
            }
        }
        if (teamMode) return seats.size() == 4; // Friend Battle: all four seats
        if (seats.size() < 2) return false;
        if (seats.size() == 2) {
            return PlayerColor.ORDER[seats.get(0)].opposite() == PlayerColor.ORDER[seats.get(1)];
        }
        return true;
    }

    private int enabledCount() {
        int c = 0;
        for (PlayerConfig p : players) {
            if (p.enabled) c += 1;
        }
        return c;
    }

    private void applyTheme() {
        boolean emerald = (prefs.theme == TableTheme.EMERALD);
        rootScroll.setBackgroundResource(emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;

        findViewById(R.id.card_players).setBackgroundResource(cardRes);
        findViewById(R.id.card_rules).setBackgroundResource(cardRes);
        findViewById(R.id.banner_resume).setBackgroundResource(cardRes);
        findViewById(R.id.btn_setup_guide).setBackgroundResource(cardRes);
        findViewById(R.id.btn_stats).setBackgroundResource(cardRes);
        findViewById(R.id.btn_setup_theme).setBackgroundResource(cardRes);
        findViewById(R.id.btn_preset_1v3).setBackgroundResource(cardRes);
        findViewById(R.id.btn_preset_2p).setBackgroundResource(cardRes);
        findViewById(R.id.btn_preset_4p).setBackgroundResource(cardRes);
        findViewById(R.id.btn_preset_blitz).setBackgroundResource(cardRes);

        ((TextView) findViewById(R.id.tv_title)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_subtitle)).setTextColor(muted);
        ((TextView) findViewById(R.id.tv_players_heading)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_rules_heading)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_package_info)).setTextColor(muted);
        ((Button) findViewById(R.id.btn_setup_guide)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_stats)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_setup_theme)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_preset_1v3)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_preset_2p)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_preset_4p)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_preset_blitz)).setTextColor(ink);

        swQuickMode.setTextColor(ink);
        swTripleSix.setTextColor(ink);
        swBlockades.setTextColor(ink);
        swBonusCapture.setTextColor(ink);
        swBonusFinish.setTextColor(ink);
        swTeamMode.setTextColor(ink);
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private int avatarFor(PlayerColor c) {
        switch (c) {
            case GREEN: return R.drawable.avatar_green;
            case YELLOW: return R.drawable.avatar_yellow;
            case BLUE: return R.drawable.avatar_blue;
            default: return R.drawable.avatar_red;
        }
    }

    private void rebuildPlayerRows() {
        playersContainer.removeAllViews();
        boolean emerald = (prefs.theme == TableTheme.EMERALD);
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;

        for (int i = 0; i < players.size(); i++) {
            final int index = i;
            final PlayerConfig cfg = players.get(i);
            final ColorPalette pal = GameTypes.getPalette(cfg.color);

            LinearLayout rowCard = new LinearLayout(this);
            rowCard.setOrientation(LinearLayout.VERTICAL);
            rowCard.setPadding(dp(10), dp(8), dp(10), dp(8));
            rowCard.setAlpha(cfg.enabled ? 1f : 0.55f);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(emerald ? 0xFF102A21 : 0xFFFFFDF8);
            bg.setCornerRadius(dp(12));
            bg.setStroke(dp(1), cfg.enabled ? pal.softBorder : 0x33888888);
            rowCard.setBackground(bg);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dp(8);
            rowCard.setLayoutParams(cardLp);

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            // Toggle swatch button
            Button toggleBtn = new Button(this);
            toggleBtn.setText(cfg.enabled ? "✓" : "+");
            toggleBtn.setTextSize(13f);
            toggleBtn.setTypeface(null, Typeface.BOLD);
            toggleBtn.setPadding(0, 0, 0, 0);
            toggleBtn.setMinWidth(0);
            toggleBtn.setMinHeight(0);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(cfg.enabled ? pal.primary : Color.TRANSPARENT);
            circle.setStroke(dp(2), pal.primary);
            toggleBtn.setBackground(circle);
            toggleBtn.setTextColor(cfg.enabled ? pal.badgeText : pal.primary);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            tlp.rightMargin = dp(8);
            toggleBtn.setLayoutParams(tlp);
            toggleBtn.setOnClickListener(v -> {
                boolean wasEnabled = cfg.enabled;
                cfg.enabled = !cfg.enabled;
                if (!isValidSeatSet(players, rules.teamMode)) {
                    cfg.enabled = wasEnabled;
                    Toast.makeText(this, "2 players: only the opposite (cross) houses can play, Red-Blue or Green-Yellow",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                storage.saveSetupPlayers(players);
                rebuildPlayerRows();
            });
            // Avatar for this seat color (same art as the game screen)
            ImageView avatar = new ImageView(this);
            avatar.setImageResource(avatarFor(cfg.color));
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackgroundResource(R.drawable.bg_avatar_ring);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            avLp.rightMargin = dp(10);
            avatar.setLayoutParams(avLp);
            topRow.addView(avatar);
            topRow.addView(toggleBtn);

            // Name EditText
            EditText nameInput = new EditText(this);
            nameInput.setText(cfg.name);
            nameInput.setHint(cfg.color.label);
            nameInput.setSingleLine(true);
            nameInput.setTextSize(13.5f);
            nameInput.setTextColor(ink);
            nameInput.setHintTextColor(muted);
            nameInput.setEnabled(cfg.enabled);
            nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(18)});
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nameInput.setLayoutParams(nlp);
            nameInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) {
                    cfg.name = s.toString();
                    storage.saveSetupPlayers(players);
                }
            });
            topRow.addView(nameInput);

            // Human / Bot cycle pill
            Button kindBtn = new Button(this);
            kindBtn.setText(cfg.kind == PlayerKind.AI ? "Bot" : "Human");
            kindBtn.setAllCaps(false);
            kindBtn.setTextSize(11.5f);
            kindBtn.setTypeface(null, Typeface.BOLD);
            kindBtn.setEnabled(cfg.enabled);
            kindBtn.setTextColor(pal.badgeText);
            GradientDrawable kbg = new GradientDrawable();
            kbg.setColor(pal.primary);
            kbg.setCornerRadius(dp(10));
            kindBtn.setBackground(kbg);
            kindBtn.setMinWidth(0);
            kindBtn.setMinimumWidth(0);
            kindBtn.setPadding(dp(10), 0, dp(10), 0);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32));
            klp.leftMargin = dp(6);
            kindBtn.setLayoutParams(klp);
            kindBtn.setOnClickListener(v -> {
                cfg.kind = (cfg.kind == PlayerKind.HUMAN) ? PlayerKind.AI : PlayerKind.HUMAN;
                storage.saveSetupPlayers(players);
                rebuildPlayerRows();
            });
            topRow.addView(kindBtn);

            rowCard.addView(topRow);

            // AI skill selector row
            if (cfg.enabled && cfg.kind == PlayerKind.AI) {
                LinearLayout diffRow = new LinearLayout(this);
                diffRow.setOrientation(LinearLayout.HORIZONTAL);
                diffRow.setGravity(Gravity.CENTER_VERTICAL);
                diffRow.setPadding(dp(42), dp(6), 0, 0);

                TextView lbl = new TextView(this);
                lbl.setText("Skill: ");
                lbl.setTextSize(11f);
                lbl.setTextColor(muted);
                diffRow.addView(lbl);

                for (AIDifficulty diff : AIDifficulty.values()) {
                    boolean selected = (cfg.difficulty == diff);
                    Button dBtn = new Button(this);
                    dBtn.setText(diff.label);
                    dBtn.setAllCaps(false);
                    dBtn.setTextSize(10.5f);
                    dBtn.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
                    dBtn.setMinWidth(0);
                    dBtn.setMinimumWidth(0);
                    dBtn.setMinHeight(0);
                    dBtn.setMinimumHeight(0);
                    dBtn.setPadding(dp(9), dp(3), dp(9), dp(3));
                    dBtn.setTextColor(selected ? 0xFF3B2500 : muted);
                    GradientDrawable dbg = new GradientDrawable();
                    dbg.setColor(selected ? 0xFFFACC15 : Color.TRANSPARENT);
                    dbg.setCornerRadius(dp(12));
                    dbg.setStroke(dp(1), selected ? 0xFFB47900 : 0x44888888);
                    dBtn.setBackground(dbg);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    dlp.rightMargin = dp(6);
                    dBtn.setLayoutParams(dlp);
                    dBtn.setOnClickListener(v -> {
                        players.get(index).difficulty = diff;
                        storage.saveSetupPlayers(players);
                        rebuildPlayerRows();
                    });
                    diffRow.addView(dBtn);
                }
                rowCard.addView(diffRow);
            }

            playersContainer.addView(rowCard);
        }
    }
}
