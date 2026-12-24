package com.kptyagi.ludo;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.auth.AuthManager;

/**
 * Luxury sign-in screen: Google sign-in + email/password + guest.
 * This is the launcher activity; on success it opens {@link MainActivity}.
 */
public class LoginActivity extends AppCompatActivity {

    private AuthManager auth;
    private EditText etEmail;
    private EditText etPassword;
    private TextView tvError;
    private Button btnSubmit;
    private TextView tvToggle;
    private boolean registerMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = new AuthManager(this);

        if (auth.isSignedIn()) {
            openMain();
            return;
        }
        buildUi();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundResource(R.drawable.bg_luxury_root);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(48), dp(24), dp(32));
        scroll.addView(root);

        TextView brand = text("LUDO", 14, R.color.gold_2, Typeface.BOLD);
        brand.setLetterSpacing(0.4f);
        root.addView(brand);

        TextView title = text(getString(R.string.app_name), 30, R.color.gold_1, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = text(getString(R.string.sign_in_title), 15, R.color.muted_lux, Typeface.NORMAL);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(28));
        root.addView(sub);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_luxury_panel);
        card.setPadding(dp(20), dp(22), dp(20), dp(22));
        root.addView(card, matchWrap());

        Button google = new Button(this);
        google.setText(R.string.continue_with_google);
        google.setAllCaps(false);
        google.setTextColor(Color.parseColor("#241405"));
        google.setTypeface(null, Typeface.BOLD);
        google.setBackgroundResource(R.drawable.bg_card_daylight);
        google.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_google, 0, 0, 0);
        google.setCompoundDrawablePadding(dp(10));
        google.setOnClickListener(v -> startGoogle());
        card.addView(google, matchWrap());

        TextView divider = text(getString(R.string.or_divider), 13, R.color.muted_lux, Typeface.NORMAL);
        divider.setGravity(Gravity.CENTER);
        divider.setPadding(0, dp(16), 0, dp(16));
        card.addView(divider, matchWrap());

        etEmail = input(getString(R.string.email_hint), android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        card.addView(etEmail, matchWrap());

        etPassword = input(getString(R.string.password_hint), android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams pLp = matchWrap();
        pLp.topMargin = dp(12);
        card.addView(etPassword, pLp);

        tvError = text("", 13, R.color.danger, Typeface.NORMAL);
        tvError.setPadding(0, dp(10), 0, 0);
        tvError.setVisibility(View.GONE);
        card.addView(tvError, matchWrap());

        btnSubmit = new Button(this);
        btnSubmit.setText(R.string.enter_ludo);
        btnSubmit.setAllCaps(false);
        btnSubmit.setTextColor(Color.parseColor("#241405"));
        btnSubmit.setTypeface(null, Typeface.BOLD);
        btnSubmit.setBackgroundResource(R.drawable.bg_gold_button);
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.topMargin = dp(16);
        btnSubmit.setOnClickListener(v -> submitEmail());
        card.addView(btnSubmit, sLp);

        tvToggle = text(getString(R.string.need_account), 14, R.color.gold_1, Typeface.NORMAL);
        tvToggle.setGravity(Gravity.CENTER);
        tvToggle.setPadding(0, dp(16), 0, 0);
        tvToggle.setOnClickListener(v -> {
            registerMode = !registerMode;
            tvToggle.setText(registerMode ? R.string.have_account : R.string.need_account);
            btnSubmit.setText(registerMode ? R.string.create_account : R.string.enter_ludo);
            tvError.setVisibility(View.GONE);
        });
        root.addView(tvToggle, matchWrap());

        Button guest = new Button(this);
        guest.setText(R.string.continue_guest);
        guest.setAllCaps(false);
        guest.setTextColor(Color.parseColor("#F5E6C4"));
        guest.setBackgroundResource(R.drawable.bg_luxury_chip);
        LinearLayout.LayoutParams gLp = matchWrap();
        gLp.topMargin = dp(20);
        guest.setOnClickListener(v -> {
            auth.signInAsGuest();
            openMain();
        });
        root.addView(guest, gLp);

        setContentView(scroll);
    }

    private void submitEmail() {
        String email = etEmail.getText().toString().trim();
        String pass = etPassword.getText().toString();
        if (email.isEmpty() || pass.isEmpty()) {
            showError(getString(R.string.auth_error_empty));
            return;
        }
        if (pass.length() < 6) {
            showError(getString(R.string.auth_error_short));
            return;
        }
        if (registerMode) {
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                showError(getString(R.string.auth_error_email));
                return;
            }
            if (!auth.registerEmail(email, pass)) {
                showError(getString(R.string.auth_error_exists));
                return;
            }
            openMain();
        } else {
            if (!auth.loginEmail(email, pass)) {
                showError(getString(R.string.auth_error_invalid));
                return;
            }
            openMain();
        }
    }

    private void startGoogle() {
        if (!auth.isGoogleConfigured()) {
            Toast.makeText(this, R.string.google_not_configured, Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = auth.getGoogleSignInIntent();
        if (intent != null) {
            startActivityForResult(intent, AuthManager.RC_GOOGLE_SIGN_IN);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AuthManager.RC_GOOGLE_SIGN_IN) {
            AuthManager.Account acct = auth.handleGoogleResult(data);
            if (acct != null) {
                openMain();
            } else {
                showError(getString(R.string.auth_error_invalid));
            }
        }
    }

    private void showError(String msg) {
        tvError.setText(msg);
        tvError.setVisibility(View.VISIBLE);
    }

    private void openMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private TextView text(String value, int sp, int colorRes, int style) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(getColor(colorRes));
        tv.setTypeface(null, style);
        return tv;
    }

    private EditText input(String hint, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setTextColor(Color.parseColor("#F5E6C4"));
        et.setHintTextColor(Color.parseColor("#8A703A"));
        et.setBackgroundResource(R.drawable.bg_luxury_input);
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        return et;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
