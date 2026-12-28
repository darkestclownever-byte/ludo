package com.kptyagi.ludo;

import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

/** Placeholder until the shop has items. */
public class ShopActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shop);

        UserPreferences prefs = new StorageManager(this).loadPreferences();
        boolean emerald = prefs.theme == TableTheme.EMERALD;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.shop_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        findViewById(R.id.card_shop).setBackgroundResource(cardRes);
        Button back = findViewById(R.id.btn_shop_back);
        back.setBackgroundResource(cardRes);
        back.setTextColor(ink);
        back.setOnClickListener(v -> finish());
    }
}
