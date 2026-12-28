package com.kptyagi.ludo;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.cloud.Friends;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

import java.util.List;
import java.util.Map;

/** Your friend code, add friends by code, see who is online, remove friends. */
public class FriendsActivity extends AppCompatActivity {

    private TextView tvCode;
    private EditText etCode;
    private TextView tvStatus;
    private LinearLayout list;
    private int ink;
    private int muted;
    private int cardRes;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_friends);

        UserPreferences prefs = new StorageManager(this).loadPreferences();
        boolean emerald = prefs.theme == TableTheme.EMERALD;
        ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;
        cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.friends_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        for (int id : new int[]{R.id.card_my_code, R.id.card_add_friend, R.id.card_friends}) {
            findViewById(id).setBackgroundResource(cardRes);
        }
        ((TextView) findViewById(R.id.tv_friends_title)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_my_code_label)).setTextColor(muted);
        ((TextView) findViewById(R.id.tv_add_label)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_friends_heading)).setTextColor(ink);
        tvCode = findViewById(R.id.tv_my_code);
        tvCode.setTextColor(0xFFE5A50A);
        etCode = findViewById(R.id.et_friend_code);
        etCode.setTextColor(ink);
        etCode.setHintTextColor(muted);
        tvStatus = findViewById(R.id.tv_friends_status);
        tvStatus.setTextColor(muted);
        list = findViewById(R.id.friends_list);

        styleButton(R.id.btn_friends_back);
        styleButton(R.id.btn_copy_code);
        styleButton(R.id.btn_add_friend);
        findViewById(R.id.btn_friends_back).setOnClickListener(v -> finish());

        if (!Friends.isLinked()) {
            tvCode.setText("—");
            setStatus("Sign in with Google to use friends.");
            findViewById(R.id.btn_copy_code).setEnabled(false);
            findViewById(R.id.btn_add_friend).setEnabled(false);
            etCode.setEnabled(false);
            return;
        }

        Friends.ensureProfile((code, ok) -> runOnUiThread(() -> {
            if (ok && code != null) {
                tvCode.setText(code);
            } else {
                tvCode.setText("—");
                setStatus("Could not load your friend code. Check your connection.");
            }
        }));

        findViewById(R.id.btn_copy_code).setOnClickListener(v -> {
            CharSequence code = tvCode.getText();
            if ("—".contentEquals(code)) return;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Friend code", code));
                Toast.makeText(this, "Friend code copied", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btn_add_friend).setOnClickListener(v -> {
            String raw = etCode.getText().toString();
            Friends.addByCode(raw, (ok, message) -> runOnUiThread(() -> {
                setStatus(message);
                if (ok) {
                    etCode.setText("");
                    reload();
                }
            }));
        });

        reload();
    }

    private void styleButton(int id) {
        Button b = findViewById(id);
        b.setTextColor(ink);
        b.setBackgroundResource(cardRes);
    }

    private void setStatus(String msg) {
        tvStatus.setText(msg);
        tvStatus.setVisibility(msg == null || msg.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void reload() {
        Friends.listRequests((incoming, iok) -> runOnUiThread(() -> {
            Friends.listSent((sent, sok) -> runOnUiThread(() -> {
                Friends.list((rows, ok) -> runOnUiThread(() -> {
                    list.removeAllViews();
                    if (!ok) {
                        setStatus("Could not load friends. Check your connection.");
                        return;
                    }
                    if (iok) {
                        for (Map<String, Object> r : incoming) {
                            list.addView(requestRow(r, true));
                        }
                    }
                    if (sok) {
                        for (Map<String, Object> r : sent) {
                            list.addView(requestRow(r, false));
                        }
                    }
                    if (rows.isEmpty() && (!iok || incoming.isEmpty()) && (!sok || sent.isEmpty())) {
                        setStatus("No friends yet. Share your code, or add a friend's code above.");
                        return;
                    }
                    setStatus("");
                    for (Map<String, Object> r : rows) {
                        list.addView(row(r));
                    }
                }));
            }));
        }));
    }

    /** Pending request row. Incoming: Accept / Decline. Sent: Cancel. Friends only after accept. */
    private View requestRow(Map<String, Object> r, boolean incoming) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(cardRes);
        row.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = new TextView(this);
        name.setText(String.valueOf(r.get("name")));
        name.setTextColor(ink);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTypeface(null, Typeface.BOLD);
        name.setSingleLine(true);
        info.addView(name);
        TextView state = new TextView(this);
        state.setText(incoming ? "Wants to be your friend" : "Request sent · waiting for approval");
        state.setTextColor(0xFFF5D27A);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        info.addView(state);
        row.addView(info);

        String uid = String.valueOf(r.get("uid"));
        if (incoming) {
            row.addView(actionButton("Accept", () -> Friends.accept(uid, (ok, message) ->
                    runOnUiThread(() -> { setStatus(message); reload(); }))));
            row.addView(actionButton("Decline", () -> Friends.decline(uid, (ok, message) ->
                    runOnUiThread(() -> { setStatus(message); reload(); }))));
        } else {
            row.addView(actionButton("Cancel", () -> Friends.cancelSent(uid, (ok, message) ->
                    runOnUiThread(() -> { setStatus(message); reload(); }))));
        }
        return row;
    }

    private Button actionButton(String label, Runnable onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(ink);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setBackgroundResource(cardRes);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private View row(Map<String, Object> r) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(cardRes);
        row.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText(String.valueOf(r.get("name")));
        name.setTextColor(ink);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTypeface(null, Typeface.BOLD);
        name.setSingleLine(true);
        info.addView(name);

        boolean online = Boolean.TRUE.equals(r.get("online"));
        TextView state = new TextView(this);
        state.setText((online ? "● Online" : "○ Offline") + "  ·  " + r.get("humanWins") + " wins");
        state.setTextColor(online ? 0xFF4ADE80 : muted);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        info.addView(state);
        row.addView(info);

        Button remove = new Button(this);
        remove.setText("Remove");
        remove.setAllCaps(false);
        remove.setTextColor(ink);
        remove.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        remove.setBackgroundResource(cardRes);
        remove.setMinHeight(dp(44));
        remove.setMinimumHeight(dp(44));
        String uid = String.valueOf(r.get("uid"));
        remove.setOnClickListener(v -> Friends.remove(uid, (ok, message) -> runOnUiThread(() -> {
            setStatus(message);
            reload();
        })));
        row.addView(remove);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
