package com.eurosimple.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Executor;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class MainActivity extends Activity {
    private static final String APP_VERSION = "v1.3";
    private static final String PREFS = "euromillon_local";
    private static final String BIOMETRIC_ENABLED = "biometric_enabled";
    private static final String KEYSTORE_TYPE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "euromillon_unlock";
    private static final String PIN_SALT = "pin_salt";
    private static final String PIN_HASH = "pin_hash";
    private static final String PIN_ITERATIONS = "pin_iterations";
    private static final int PIN_HASH_ITERATIONS = 10000;
    private static final int PIN_HASH_ITERATIONS_LEGACY = 120000;
    private static final String SAVED_COMBINATIONS = "saved_combinations";
    private static final String CUSTOM_DRAWS = "custom_draws";
    private static final String SYNCED_DRAWS = "synced_draws";
    private static final String LAST_SYNC_SOURCE = "last_sync_source";
    private static final String LAST_SYNC_AT = "last_sync_at";

    private static final String OFFICIAL_API_URL =
            "https://apim.prd.natlot.be/api/v4/draw-games/draws?game-names=Euro%20Millions&previous-draws=60";
    private static final String FALLBACK_CSV_URL =
            "https://docs.google.com/spreadsheets/d/e/2PACX-1vRy91wfK2JteoMi1ZOhGm0D1RKJfDTbEOj6rfnrB6-X7n2Q1nfFwBZBpcivHRdg3pSwxSQgLA3KpW7v/pub?output=csv";

    private static final int HOT_LIMIT_NUMBERS = 25;
    private static final int COLD_LIMIT_NUMBERS = 25;
    private static final int HOT_LIMIT_STARS = 4;
    private static final int COLD_LIMIT_STARS = 4;

    private static final int NAVY = Color.rgb(9, 20, 42);
    private static final int PANEL = Color.rgb(19, 36, 66);
    private static final int PANEL_ALT = Color.rgb(26, 48, 86);
    private static final int BORDER = Color.rgb(45, 73, 120);
    private static final int BLUE = Color.rgb(43, 111, 209);
    private static final int GOLD = Color.rgb(255, 193, 7);
    private static final int WHITE = Color.rgb(244, 247, 252);
    private static final int MUTED = Color.rgb(169, 184, 207);
    private static final int HOT_COLOR = Color.rgb(255, 107, 53);
    private static final int HOT_BG = Color.argb(46, 255, 107, 53);
    private static final int COLD_COLOR = Color.rgb(79, 195, 247);
    private static final int COLD_BG = Color.argb(42, 79, 195, 247);
    private static final int MATCH_COLOR = Color.rgb(52, 211, 153);
    private static final int DANGER_COLOR = Color.rgb(220, 76, 100);

    private static final int PAGE_GENERATE = 0;
    private static final int PAGE_BOLETO = 1;
    private static final int PAGE_HISTORY = 2;
    private static final int PAGE_SAVED = 3;
    private static final int PAGE_VERIFY = 4;

    private static final int TEMP_COLD = -1;
    private static final int TEMP_NEUTRAL = 0;
    private static final int TEMP_HOT = 1;

    private SharedPreferences preferences;
    private List<Draw> baseDraws3m;
    private List<Draw> baseDraws6m;
    private final List<Draw> syncedDraws = new ArrayList<>();
    private final List<Draw> customDraws = new ArrayList<>();
    private final List<SavedCombination> saved = new ArrayList<>();
    private List<Draw> cachedDraws;
    private FrequencyProfile cachedProfile;
    private int cachedDrawsPeriod = -1;
    private boolean drawsCacheDirty = true;
    private boolean pagesPrebuilt;
    private FrameLayout content;
    private LinearLayout navigation;
    private final View[] pageCache = new View[5];
    private int page = PAGE_GENERATE;
    private int periodMonths = 6;
    private int betCount = 1;
    private final List<Combination> generatedBets = new ArrayList<>();
    private final List<Integer> manualNumbers = new ArrayList<>();
    private final List<Integer> manualStars = new ArrayList<>();
    private final Map<String, TextView> manualBallViews = new HashMap<>();
    private final Map<String, LinearLayout> manualBallCells = new HashMap<>();
    private TextView manualSelectionInfo;
    private TextView manualPreviewSummary;
    private TextView manualSaveButton;
    private LinearLayout manualCombinationPreview;
    private PreviewSlot[] previewNumberSlots;
    private PreviewSlot[] previewStarSlots;
    private String generatedMethod = "";
    private String generatedLabel = "";
    private boolean pendingScrollToResults;
    private boolean syncing;
    private boolean startupSyncTriggered;
    private boolean presentationShown;
    private boolean authenticated;
    private boolean showingPin;
    private boolean requireUnlockOnResume;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        baseDraws3m = readDraws("historico_3m.json", false);
        baseDraws6m = readDraws("historico_6m.json", false);
        readSyncedDraws();
        readCustomDraws();
        readSavedCombinations();
        showPresentation();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                openWithLock();
            }
        }, 250);
    }

    @Override
    protected void onStop() {
        if (authenticated && !showingPin && isBiometricLockEnabled()) {
            requireUnlockOnResume = true;
        }
        super.onStop();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (requireUnlockOnResume && authenticated && isBiometricLockEnabled()) {
            requireUnlockOnResume = false;
            if (canUseBiometric()) {
                showBiometricLockScreen();
            } else {
                showPinLockScreen();
            }
        }
    }

    private void openWithLock() {
        boolean legacyPin = preferences.getBoolean("pin_enabled", true);
        if (!preferences.contains(BIOMETRIC_ENABLED) && legacyPin) {
            setBiometricLockEnabled(true);
        }
        if (!isBiometricLockEnabled()) {
            enterMainApp();
        } else if (canUseBiometric()) {
            showBiometricLockScreen();
        } else {
            showPinLockScreen();
        }
    }

    private void showPresentation() {
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL);
        splash.setGravity(Gravity.CENTER);
        splash.setPadding(dp(28), dp(28), dp(28), dp(28));
        splash.setBackgroundColor(NAVY);
        ImageView logo = new ImageView(this);
        logo.setImageResource(getApplicationInfo().icon);
        splash.addView(logo, new LinearLayout.LayoutParams(dp(112), dp(112)));
        TextView title = label("EuroMillón", 30, WHITE, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(18);
        splash.addView(title, titleParams);
        TextView subtitle = label("Sorteos, temperaturas y tus combinaciones · " + APP_VERSION, 14, MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(8);
        splash.addView(subtitle, subtitleParams);
        setContentView(splash);
    }

    private boolean isBiometricLockEnabled() {
        return preferences.getBoolean(BIOMETRIC_ENABLED, false);
    }

    private void setBiometricLockEnabled(boolean enabled) {
        if (!preferences.edit().putBoolean(BIOMETRIC_ENABLED, enabled).commit()) {
            throw new IllegalStateException("No se pudo guardar la configuracion de la huella.");
        }
    }

    private boolean canUseBiometric() {
        if (Build.VERSION.SDK_INT < 28
                || !getPackageManager().hasSystemFeature("android.hardware.fingerprint")) {
            return false;
        }
        try {
            Class<?> managerClass = Class.forName("android.hardware.biometrics.BiometricManager");
            Object manager = managerClass.getMethod("from", Context.class).invoke(null, this);
            Object result = managerClass.getMethod("canAuthenticate").invoke(manager);
            return Integer.valueOf(0).equals(result);
        } catch (NoSuchMethodException | ClassNotFoundException exception) {
            try {
                newBiometricPrompt(new Executor() {
                    @Override
                    public void execute(Runnable runnable) {
                        runOnUiThread(runnable);
                    }
                }, new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                    }

                    @Override
                    public void onAuthenticationFailed() {
                    }
                });
                return true;
            } catch (Exception inner) {
                return false;
            }
        } catch (Exception exception) {
            return false;
        }
    }


    private boolean biometricKeyExists() {
        try {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_TYPE);
            keyStore.load(null);
            return keyStore.containsAlias(KEY_ALIAS);
        } catch (Exception exception) {
            return false;
        }
    }

    private void generateBiometricKey() throws Exception {
        KeyGenerator keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_TYPE);
        keyGenerator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .build());
        keyGenerator.generateKey();
    }

    private void showBiometricLockScreen() {
        showingPin = true;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(28), dp(24), dp(28), dp(24));
        layout.setBackgroundColor(NAVY);

        ImageView logo = new ImageView(this);
        logo.setImageResource(getApplicationInfo().icon);
        layout.addView(logo, new LinearLayout.LayoutParams(dp(88), dp(88)));

        TextView title = label("EuroMillón", 26, WHITE, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(16);
        layout.addView(title, titleParams);

        TextView hint = label("Desbloquea con tu huella dactilar para entrar.", 14, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(8);
        layout.addView(hint, hintParams);

        final TextView status = label("", 13, GOLD, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(14);
        layout.addView(status, statusParams);

        TextView unlock = actionButton("Desbloquear con huella", true, null);
        LinearLayout.LayoutParams unlockParams = matchWrap();
        unlockParams.topMargin = dp(18);
        layout.addView(unlock, unlockParams);
        unlock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startBiometricPrompt(status);
            }
        });

        setContentView(layout);
        startBiometricPrompt(status);
    }

    private boolean hasPin() {
        return preferences.contains(PIN_HASH);
    }

    private void storePin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derivePinHash(pin, salt, PIN_HASH_ITERATIONS);
        if (!preferences.edit()
                .putString(PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                .putInt(PIN_ITERATIONS, PIN_HASH_ITERATIONS)
                .commit()) {
            throw new IllegalStateException("No se pudo guardar el PIN.");
        }
    }

    private boolean verifyPin(String pin) {
        if (!hasPin()) {
            return false;
        }
        byte[] salt = Base64.decode(preferences.getString(PIN_SALT, ""), Base64.NO_WRAP);
        byte[] expected = Base64.decode(preferences.getString(PIN_HASH, ""), Base64.NO_WRAP);
        int iterations = preferences.getInt(PIN_ITERATIONS, PIN_HASH_ITERATIONS_LEGACY);
        boolean valid = MessageDigest.isEqual(expected, derivePinHash(pin, salt, iterations));
        if (valid && iterations != PIN_HASH_ITERATIONS) {
            storePin(pin);
        }
        return valid;
    }

    private byte[] derivePinHash(String pin, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo verificar el PIN.", exception);
        } finally {
            spec.clearPassword();
        }
    }

    private EditText pinField(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setHintTextColor(MUTED);
        field.setTextColor(WHITE);
        field.setGravity(Gravity.CENTER);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setSingleLine(true);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        field.setPadding(dp(14), dp(8), dp(14), dp(8));
        field.setBackground(rounded(PANEL, 12, BORDER));
        return field;
    }

    private void showPinLockScreen() {
        showingPin = true;
        final boolean setup = !hasPin();
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(28), dp(24), dp(28), dp(24));
        layout.setBackgroundColor(NAVY);

        TextView title = label(setup ? "Crea tu PIN de respaldo" : "Introduce tu PIN", 26, WHITE, true);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, matchWrap());
        TextView hint = label(setup
                ? "Tu dispositivo no permite huella. Elige un PIN de 4 a 8 cifras para desbloquear."
                : "Desbloquea con tu PIN de respaldo.", 14, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(10);
        hintParams.bottomMargin = dp(22);
        layout.addView(hint, hintParams);

        final EditText pin = pinField("PIN");
        layout.addView(pin, matchWrap());
        final EditText confirmation;
        if (setup) {
            confirmation = pinField("Repite el PIN");
            LinearLayout.LayoutParams confirmParams = matchWrap();
            confirmParams.topMargin = dp(12);
            layout.addView(confirmation, confirmParams);
        } else {
            confirmation = null;
        }

        TextView enter = actionButton(setup ? "Guardar PIN y entrar" : "Entrar", true, null);
        LinearLayout.LayoutParams enterParams = matchWrap();
        enterParams.topMargin = dp(16);
        layout.addView(enter, enterParams);
        enter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String value = pin.getText().toString();
                if (setup) {
                    if (!value.matches("[0-9]{4,8}")) {
                        message("El PIN debe tener entre 4 y 8 cifras.");
                    } else if (!value.equals(confirmation.getText().toString())) {
                        confirmation.setError("Los PIN no coinciden");
                    } else {
                        storePin(value);
                        setBiometricLockEnabled(true);
                        enterMainApp();
                    }
                } else if (verifyPin(value)) {
                    enterMainApp();
                } else {
                    pin.setText("");
                    pin.setError("PIN incorrecto");
                }
            }
        });

        setContentView(layout);
    }

    private void startBiometricPrompt(final TextView status) {
        if (!canUseBiometric()) {
            status.setText("El desbloqueo con huella no está disponible en este dispositivo.");
            return;
        }
        final BiometricPrompt.CryptoObject cryptoObject;
        try {
            cryptoObject = createBiometricCryptoObject();
        } catch (Exception exception) {
            status.setText("No se pudo preparar la huella. Inténtalo de nuevo.");
            return;
        }
        try {
            Executor executor = new Executor() {
                @Override
                public void execute(Runnable runnable) {
                    runOnUiThread(runnable);
                }
            };
            BiometricPrompt.AuthenticationCallback callback = new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    enterMainApp();
                }

                @Override
                public void onAuthenticationError(int errorCode, CharSequence errString) {
                    status.setText(String.valueOf(errString)
                            + " Pulsa el botón para intentarlo de nuevo.");
                }

                @Override
                public void onAuthenticationFailed() {
                    status.setText("Huella no reconocida. Inténtalo de nuevo.");
                }
            };
            Object prompt = newBiometricPrompt(executor, callback);
            authenticateWithPrompt(prompt, cryptoObject, executor, callback);
        } catch (Exception exception) {
            status.setText("No se pudo abrir el lector de huellas.");
        }
    }

    private Object newBiometricPrompt(Executor executor,
                                      BiometricPrompt.AuthenticationCallback callback) throws Exception {
        Class<?> promptClass = Class.forName("android.hardware.biometrics.BiometricPrompt");
        try {
            return promptClass.getConstructor(Context.class, Executor.class,
                    BiometricPrompt.AuthenticationCallback.class).newInstance(this, executor, callback);
        } catch (NoSuchMethodException exception) {
            java.lang.reflect.Constructor<?> ctor = promptClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        }
    }

    private void authenticateWithPrompt(Object prompt, BiometricPrompt.CryptoObject cryptoObject,
                                        Executor executor, BiometricPrompt.AuthenticationCallback callback)
            throws Exception {
        Class<?> promptClass = Class.forName("android.hardware.biometrics.BiometricPrompt");
        try {
            Class<?> builderClass = Class.forName("android.hardware.biometrics.BiometricPrompt$PromptInfo$Builder");
            Object builder = builderClass.getConstructor().newInstance();
            builderClass.getMethod("setTitle", CharSequence.class).invoke(builder, "EuroMillón");
            builderClass.getMethod("setSubtitle", CharSequence.class).invoke(builder, "Verifica tu huella dactilar");
            builderClass.getMethod("setNegativeButtonText", CharSequence.class).invoke(builder, "Cancelar");
            builderClass.getMethod("setDeviceCredentialAllowed", boolean.class).invoke(builder, false);
            Object info = builderClass.getMethod("build").invoke(builder);
            Class<?> infoClass = Class.forName("android.hardware.biometrics.BiometricPrompt$PromptInfo");
            promptClass.getMethod("authenticate", infoClass, BiometricPrompt.CryptoObject.class)
                    .invoke(prompt, info, cryptoObject);
            return;
        } catch (NoSuchMethodException | ClassNotFoundException exception) {
        }
        Class<?> cryptoClass = Class.forName("android.hardware.biometrics.BiometricPrompt$CryptoObject");
        Class<?> signalClass = Class.forName("android.os.CancellationSignal");
        promptClass.getMethod("authenticate", cryptoClass, signalClass, Executor.class,
                BiometricPrompt.AuthenticationCallback.class)
                .invoke(prompt, cryptoObject, null, executor, callback);
    }

    private BiometricPrompt.CryptoObject createBiometricCryptoObject() throws Exception {
        try {
            return buildBiometricCryptoObject();
        } catch (Exception exception) {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_TYPE);
            keyStore.load(null);
            keyStore.deleteEntry(KEY_ALIAS);
            generateBiometricKey();
            return buildBiometricCryptoObject();
        }
    }

    private BiometricPrompt.CryptoObject buildBiometricCryptoObject() throws Exception {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE_TYPE);
        keyStore.load(null);
        SecretKey key = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        if (key == null) {
            generateBiometricKey();
            keyStore.load(null);
            key = (SecretKey) keyStore.getKey(KEY_ALIAS, null);
        }
        Cipher cipher = Cipher.getInstance(KeyProperties.KEY_ALGORITHM_AES + "/"
                + KeyProperties.BLOCK_MODE_GCM + "/"
                + KeyProperties.ENCRYPTION_PADDING_NONE);
        cipher.init(Cipher.ENCRYPT_MODE, key);
        return new BiometricPrompt.CryptoObject(cipher);
    }

    private void showBiometricSettingsScreen() {
        showingPin = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NAVY);
        root.setFitsSystemWindows(true);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(24));

        boolean available = canUseBiometric();
        boolean enabled = isBiometricLockEnabled();

        TextView title = label("Bloqueo biométrico", 26, WHITE, true);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, matchWrap());
        TextView hint = label(available
                ? (enabled ? "El desbloqueo con huella está activo." : "El desbloqueo con huella está desactivado.")
                : "Tu dispositivo no permite huella; se usará un PIN de respaldo.", 14,
                enabled ? GOLD : MUTED, true);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(8);
        hintParams.bottomMargin = dp(18);
        layout.addView(hint, hintParams);

        TextView toggleLock = actionButton(enabled ? "Desactivar bloqueo" : "Activar bloqueo", false, null);
        layout.addView(toggleLock, matchWrap());
        toggleLock.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (isBiometricLockEnabled()) {
                    setBiometricLockEnabled(false);
                    renderMain();
                    message("Bloqueo desactivado");
                } else if (canUseBiometric()) {
                    try {
                        if (!biometricKeyExists()) {
                            generateBiometricKey();
                        }
                    } catch (Exception exception) {
                        message("No se pudo preparar la huella en el dispositivo.");
                        return;
                    }
                    setBiometricLockEnabled(true);
                    renderMain();
                    message("Bloqueo por huella activado");
                } else if (!hasPin()) {
                    showPinLockScreen();
                } else {
                    setBiometricLockEnabled(true);
                    renderMain();
                    message("Bloqueo por PIN activado");
                }
            }
        });

        TextView cancel = actionButton("Volver", false, null);
        LinearLayout.LayoutParams cancelParams = matchWrap();
        cancelParams.topMargin = dp(10);
        layout.addView(cancel, cancelParams);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                renderMain();
            }
        });

        root.addView(scrollView(layout), matchWrap());
        setContentView(root);
    }


    private void enterMainApp() {
        showingPin = false;
        authenticated = true;
        requireUnlockOnResume = false;
        if (!presentationShown) {
            presentationShown = true;
            showGamePresentation();
        } else {
            renderMain();
        }
        if (!startupSyncTriggered) {
            startupSyncTriggered = true;
            syncDraws(true);
        }
    }

    private void showGamePresentation() {
        int goldDark = Color.rgb(191, 144, 0);
        int cardBg = Color.rgb(246, 248, 252);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setFitsSystemWindows(true);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(24), dp(28), dp(24), dp(24));

        ImageView logo = new ImageView(this);
        logo.setImageResource(getApplicationInfo().icon);
        layout.addView(logo, new LinearLayout.LayoutParams(dp(92), dp(92)));

        TextView title = label("Bienvenido a EuroMillón", 24, NAVY, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(14);
        layout.addView(title, titleParams);

        TextView subtitle = label("El juego de Loterías y Apuestas del Estado", 14, goldDark, true);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(4);
        layout.addView(subtitle, subtitleParams);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(rounded(cardBg, 14, BORDER));
        LinearLayout.LayoutParams cardParams = matchWrap();
        cardParams.topMargin = dp(18);
        layout.addView(card, cardParams);

        card.addView(label("¿Cómo se juega?", 16, NAVY, true));
        addGap(card, 6);
        card.addView(label("Elige 5 números del 1 al 50 y 2 estrellas del 1 al 12. "
                + "Los sorteos se celebran martes y viernes.", 13, NAVY, false));
        addGap(card, 12);
        card.addView(label("Tu app, paso a paso", 16, NAVY, true));
        addGap(card, 6);
        String[] features = {
                "Genera combinaciones por criterios: calientes, frías, mixta 80/20 o aleatoria.",
                "Rellena tu boleto manual tocando bolas con su temperatura y frecuencia.",
                "Sincroniza los sorteos oficiales y consulta el historial de 3 o 6 meses.",
                "Guarda tus combinaciones y comprueba tus aciertos frente al último sorteo."
        };
        for (String feature : features) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView dot = label("•  ", 13, goldDark, true);
            row.addView(dot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView text = label(feature, 13, NAVY, false);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.topMargin = dp(4);
            card.addView(row, rowParams);
        }
        addGap(card, 10);
        card.addView(label("Las frecuencias describen el pasado y no predicen resultados futuros. "
                + "Juega con responsabilidad.", 11, MUTED, false));

        TextView start = actionButton("Comenzar", true, null);
        LinearLayout.LayoutParams startParams = matchWrap();
        startParams.topMargin = dp(20);
        layout.addView(start, startParams);
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                renderMain();
            }
        });

        root.addView(scrollView(layout), matchWrap());
        setContentView(root);
    }

    private void renderMain() {
        showingPin = false;
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(NAVY);
        screen.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(8), dp(14), dp(8));
        ImageView logo = new ImageView(this);
        logo.setImageResource(getApplicationInfo().icon);
        header.addView(logo, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.VERTICAL);
        titleWrap.addView(label("EuroMillón", 19, WHITE, true));
        titleWrap.addView(label(APP_VERSION + " · " + (isBiometricLockEnabled() ? "Huella activa" : "Sin bloqueo"),
                11, MUTED, false));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = dp(10);
        header.addView(titleWrap, titleParams);
        TextView biometricButton = actionButton("Huella", false, null);
        header.addView(biometricButton, new LinearLayout.LayoutParams(dp(64), dp(40)));
        biometricButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showBiometricSettingsScreen();
            }
        });
        screen.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

        content = new FrameLayout(this);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        screen.addView(content, contentParams);
        navigation = new LinearLayout(this);
        navigation.setGravity(Gravity.CENTER);
        navigation.setBackgroundColor(PANEL);
        screen.addView(navigation, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));
        setContentView(screen);
        renderPage();
        schedulePagesPrebuild();
    }

    private void schedulePagesPrebuild() {
        if (pagesPrebuilt) {
            return;
        }
        pagesPrebuilt = true;
        Handler handler = new Handler(Looper.getMainLooper());
        int[] pagesToBuild = {PAGE_BOLETO, PAGE_HISTORY, PAGE_SAVED, PAGE_VERIFY};
        for (int i = 0; i < pagesToBuild.length; i++) {
            final int targetPage = pagesToBuild[i];
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing() || isDestroyed() || showingPin || content == null) {
                        return;
                    }
                    if (page == targetPage || pageCache[targetPage] != null) {
                        return;
                    }
                    switch (targetPage) {
                        case PAGE_BOLETO:
                            pageCache[targetPage] = scrollView(buildBoletoPage());
                            break;
                        case PAGE_HISTORY:
                            pageCache[targetPage] = scrollView(buildHistoryPage());
                            break;
                        case PAGE_SAVED:
                            pageCache[targetPage] = scrollView(buildSavedPage());
                            break;
                        case PAGE_VERIFY:
                            pageCache[targetPage] = scrollView(buildVerifyPage());
                            break;
                    }
                }
            }, 1000 + i * 800);
        }
    }

    private void renderPage() {
        renderPage(true);
    }

    private void renderPage(boolean refresh) {
        if (content == null || navigation == null) {
            return;
        }
        final int previousScrollY = content.getChildCount() > 0
                && content.getChildAt(0) instanceof ScrollView
                ? ((ScrollView) content.getChildAt(0)).getScrollY() : 0;
        final boolean restoreScroll = refresh && !pendingScrollToResults && previousScrollY > 0;
        if (refresh) {
            for (int i = 0; i < pageCache.length; i++) {
                pageCache[i] = null;
            }
        }
        content.removeAllViews();
        navigation.removeAllViews();

        View pageView = pageCache[page];
        if (pageView == null) {
            switch (page) {
                case PAGE_GENERATE:
                    LinearLayout generateLayout = buildGeneratePage();
                    pageView = scrollView(generateLayout);
                    if (pendingScrollToResults) {
                        pendingScrollToResults = false;
                        final ScrollView generateScroll = (ScrollView) pageView;
                        final View resultsCard = generateLayout.findViewWithTag("generated_results");
                        if (resultsCard != null) {
                            generateScroll.post(new Runnable() {
                                @Override
                                public void run() {
                                    generateScroll.smoothScrollTo(0, Math.max(0, resultsCard.getTop() - dp(8)));
                                }
                            });
                        }
                    }
                    break;
                case PAGE_BOLETO:
                    pageView = scrollView(buildBoletoPage());
                    break;
                case PAGE_HISTORY:
                    pageView = scrollView(buildHistoryPage());
                    break;
                case PAGE_SAVED:
                    pageView = scrollView(buildSavedPage());
                    break;
                case PAGE_VERIFY:
                    pageView = scrollView(buildVerifyPage());
                    break;
                default:
                    throw new IllegalStateException("Pestaña desconocida: " + page);
            }
            pageCache[page] = pageView;
        } else {
            pendingScrollToResults = false;
        }
        content.addView(pageView);
        if (restoreScroll && pageView instanceof ScrollView) {
            final ScrollView restoredPage = (ScrollView) pageView;
            restoredPage.post(new Runnable() {
                @Override
                public void run() {
                    restoredPage.scrollTo(0, previousScrollY);
                }
            });
        }

        String[] names = {"Generar", "Boleto", "Historial", "Guardadas", "Verificar"};
        for (int i = 0; i < names.length; i++) {
            final int selected = i;
            TextView tab = label(names[i], 11, page == i ? GOLD : MUTED, page == i);
            tab.setGravity(Gravity.CENTER);
            tab.setMinHeight(dp(50));
            navigation.addView(tab, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
            tab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    page = selected;
                    renderPage(false);
                }
            });
        }
    }

    private LinearLayout buildGeneratePage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Genera una combinación", 22, WHITE, true));
        pageLayout.addView(label("Elige el periodo, número de apuestas y pulsa un criterio para generar.", 13, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 12);
        addSectionTitle(pageLayout, "Apuestas a generar (1–5)");
        addGap(pageLayout, 8);
        addBetCountPicker(pageLayout);
        addGap(pageLayout, 16);
        addSectionTitle(pageLayout, "Criterio de generación");
        addGap(pageLayout, 8);
        addCriteriaGrid(pageLayout);

        FrequencyProfile profile = cachedProfile();

        if (!generatedBets.isEmpty()) {
            addGap(pageLayout, 16);
            LinearLayout card = section(pageLayout);
            card.setTag("generated_results");
            card.setBackground(rounded(PANEL_ALT, 16, GOLD));
            String heading = generatedBets.size() == 1
                    ? "Tu combinación · " + generatedLabel
                    : "Tus " + generatedBets.size() + " apuestas · " + generatedLabel;
            card.addView(label(heading, 16, WHITE, true));
            addGap(card, 8);
            addTemperatureLegend(card);

            for (int i = 0; i < generatedBets.size(); i++) {
                final int betIndex = i;
                final Combination bet = generatedBets.get(i);
                addGap(card, 12);
                LinearLayout betCard = new LinearLayout(this);
                betCard.setOrientation(LinearLayout.VERTICAL);
                betCard.setPadding(dp(8), dp(10), dp(8), dp(10));
                betCard.setBackground(rounded(NAVY, 12, BORDER));

                if (generatedBets.size() > 1) {
                    LinearLayout betHeader = new LinearLayout(this);
                    betHeader.setGravity(Gravity.CENTER_VERTICAL);
                    betHeader.addView(label("Apuesta " + (betIndex + 1), 14, GOLD, true),
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    TextView saveOne = actionButton("Guardar", false, null);
                    saveOne.setTextSize(12);
                    saveOne.setMinHeight(dp(34));
                    saveOne.setPadding(dp(12), dp(5), dp(12), dp(5));
                    saveOne.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            saved.add(0, new SavedCombination(generatedLabel + " · #" + (betIndex + 1),
                                    new ArrayList<>(bet.numbers), new ArrayList<>(bet.stars)));
                            persistSavedCombinations();
                            message("Apuesta " + (betIndex + 1) + " guardada");
                            renderPage();
                        }
                    });
                    betHeader.addView(saveOne);
                    betCard.addView(betHeader, matchWrap());
                    addGap(betCard, 6);
                }
                betCard.addView(label(buildTemperatureSummary(bet, profile), 12, MUTED, false));
                addGap(betCard, 8);
                betCard.addView(label("Números", 12, MUTED, true));
                addGap(betCard, 6);
                addTemperatureBalls(betCard, bet.numbers, false, profile);
                addGap(betCard, 10);
                betCard.addView(label("Estrellas", 12, MUTED, true));
                addGap(betCard, 6);
                addTemperatureBalls(betCard, bet.stars, true, profile);
                card.addView(betCard, matchWrap());
            }

            addGap(card, 14);
            TextView save = actionButton(
                    generatedBets.size() == 1 ? "Guardar combinación" : "Guardar todas (" + generatedBets.size() + ")",
                    true, null);
            card.addView(save, matchWrap());
            addGap(card, 8);

            addGap(card, 8);
            TextView regen = actionButton(generatedBets.size() == 1 ? "Generar otra" : "Generar otras", false, null);
            card.addView(regen, matchWrap());
            addGap(card, 8);
            TextView clearGenerated = actionButton("Limpiar combinaciones generadas", false, null);
            card.addView(clearGenerated, matchWrap());
            clearGenerated.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    generatedBets.clear();
                    generatedMethod = "";
                    generatedLabel = "";
                    renderPage();
                    message("Combinaciones generadas limpiadas");
                }
            });

            save.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    for (int i = generatedBets.size() - 1; i >= 0; i--) {
                        Combination bet = generatedBets.get(i);
                        String labelText = generatedBets.size() == 1
                                ? generatedLabel
                                : generatedLabel + " · #" + (i + 1);
                        saved.add(0, new SavedCombination(labelText,
                                new ArrayList<>(bet.numbers), new ArrayList<>(bet.stars)));
                    }
                    persistSavedCombinations();
                    message(generatedBets.size() == 1
                            ? "Combinación guardada"
                            : generatedBets.size() + " apuestas guardadas");
                    renderPage();
                }
            });
            regen.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    generate(generatedMethod);
                }
            });
        }
        addGap(pageLayout, 12);
        pageLayout.addView(label("Las frecuencias describen sorteos pasados (" + activeDraws().size()
                + " sorteos en " + periodMonths + " meses) y no predicen resultados futuros.", 12, MUTED, false));
        return pageLayout;
    }

    private LinearLayout buildBoletoPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Boleto manual", 22, WHITE, true));
        pageLayout.addView(label("Toca las bolas para elegir 5 números y 2 estrellas.", 13, MUTED, false));
        FrequencyProfile profile = cachedProfile();
        addManualTicket(pageLayout, profile);
        addGap(pageLayout, 8);
        pageLayout.addView(label("Las frecuencias describen sorteos pasados (" + activeDraws().size()
                + " sorteos en " + periodMonths + " meses) y no predicen resultados futuros.", 12, MUTED, false));
        return pageLayout;
    }

    private void addManualTicket(LinearLayout parent, final FrequencyProfile profile) {
        addGap(parent, 6);
        LinearLayout ticket = section(parent);
        GradientDrawable ticketBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(26, 48, 86), PANEL_ALT});
        ticketBg.setCornerRadius(dp(16));
        ticket.setBackground(ticketBg);
        addTemperatureLegend(ticket);
        addGap(ticket, 8);
        manualSelectionInfo = label("Números: " + manualNumbers.size() + "/5   ·   Estrellas: "
                + manualStars.size() + "/2", 13, NAVY, true);
        manualSelectionInfo.setGravity(Gravity.CENTER);
        manualSelectionInfo.setPadding(dp(14), dp(6), dp(14), dp(6));
        manualSelectionInfo.setBackground(rounded(GOLD, 100, 0));
        FrameLayout infoWrap = new FrameLayout(this);
        infoWrap.addView(manualSelectionInfo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        ticket.addView(infoWrap, matchWrap());
        manualBallViews.clear();
        manualBallCells.clear();

        addGap(ticket, 6);
        addTicketSectionTitle(ticket, "Números");
        addManualBallGrid(ticket, false, 6, profile);
        addGap(ticket, 6);
        addTicketSectionTitle(ticket, "Estrellas de la suerte");
        addManualBallGrid(ticket, true, 6, profile);

        addGap(ticket, 6);
        LinearLayout ticketActions = new LinearLayout(this);
        ticketActions.setOrientation(LinearLayout.HORIZONTAL);
        TextView randomize = actionButton("Aleatorio", false, null);
        TextView clear = actionButton("Limpiar", false, null);
        manualSaveButton = actionButton("Guardar", true, null);
        ticketActions.addView(randomize, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        clearParams.leftMargin = dp(6);
        ticketActions.addView(clear, clearParams);
        LinearLayout.LayoutParams saveActionParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        saveActionParams.leftMargin = dp(6);
        ticketActions.addView(manualSaveButton, saveActionParams);
        ticket.addView(ticketActions, matchWrap());
        randomize.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                manualNumbers.clear();
                manualNumbers.addAll(randomValues(50, 5));
                manualStars.clear();
                manualStars.addAll(randomValues(12, 2));
                refreshManualTicket(profile);
                message("Boleto aleatorio listo");
            }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                manualNumbers.clear();
                manualStars.clear();
                refreshManualTicket(profile);
                message("Boleto limpio");
            }
        });

        addGap(ticket, 6);
        manualCombinationPreview = new LinearLayout(this);
        manualCombinationPreview.setOrientation(LinearLayout.VERTICAL);
        manualCombinationPreview.setPadding(dp(10), dp(6), dp(10), dp(6));
        manualCombinationPreview.setBackground(rounded(NAVY, 12, BORDER));
        ticket.addView(manualCombinationPreview, matchWrap());
        renderManualCombinationPreview(profile);

        boolean complete = manualNumbers.size() == 5 && manualStars.size() == 2;
        manualSaveButton.setEnabled(complete);
        manualSaveButton.setAlpha(complete ? 1f : 0.45f);
        manualSaveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (manualNumbers.size() != 5 || manualStars.size() != 2) {
                    return;
                }
                saved.add(0, new SavedCombination("Boleto manual · " + periodMonths + " meses",
                        new ArrayList<>(manualNumbers), new ArrayList<>(manualStars)));
                persistSavedCombinations();
                manualNumbers.clear();
                manualStars.clear();
                message("Combinación manual guardada");
                renderPage();
            }
        });
    }

    private void renderManualCombinationPreview(FrequencyProfile profile) {
        if (manualCombinationPreview == null) {
            return;
        }
        if (previewNumberSlots == null || previewNumberSlots.length == 0
                || previewNumberSlots[0].cell.getParent() != manualCombinationPreview) {
            buildManualPreviewSlots(profile);
        }
        updateManualPreviewRow(previewNumberSlots, manualNumbers, profile);
        updateManualPreviewRow(previewStarSlots, manualStars, profile);
        if (manualPreviewSummary != null) {
            manualPreviewSummary.setText(buildTemperatureSummary(
                    new Combination(manualNumbers, manualStars), profile));
        }
    }

    private void buildManualPreviewSlots(FrequencyProfile profile) {
        manualCombinationPreview.removeAllViews();
        manualCombinationPreview.addView(label("Combinación que estás rellenando", 13, GOLD, true));
        addGap(manualCombinationPreview, 4);
        previewNumberSlots = buildManualPreviewRow(manualCombinationPreview, 5, false, profile);
        addGap(manualCombinationPreview, 4);
        previewStarSlots = buildManualPreviewRow(manualCombinationPreview, 2, true, profile);
        addGap(manualCombinationPreview, 6);
        manualPreviewSummary = label("", 11, GOLD, true);
        manualPreviewSummary.setGravity(Gravity.CENTER);
        manualCombinationPreview.addView(manualPreviewSummary, matchWrap());
    }

    private PreviewSlot[] buildManualPreviewRow(LinearLayout parent, int slots, boolean stars,
                                                FrequencyProfile profile) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        PreviewSlot[] result = new PreviewSlot[slots];
        for (int i = 0; i < slots; i++) {
            LinearLayout.LayoutParams slotParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) {
                slotParams.leftMargin = dp(4);
            }
            PreviewSlot slot = buildPreviewSlot(stars, profile);
            row.addView(slot.holder, slotParams);
            result[i] = slot;
        }
        parent.addView(row, matchWrap());
        return result;
    }

    private PreviewSlot buildPreviewSlot(boolean stars, FrequencyProfile profile) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(2), dp(5), dp(2), dp(5));
        int ballSize = stars ? dp(36) : dp(34);
        TextView ballView = ball(1, stars, 0, 0);
        cell.addView(ballView, new LinearLayout.LayoutParams(ballSize, ballSize));
        TextView tag = label("", 9, MUTED, true);
        tag.setSingleLine(true);
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tagParams = matchWrap();
        tagParams.topMargin = dp(5);
        cell.addView(tag, tagParams);
        TextView freq = label("", 10, WHITE, false);
        freq.setGravity(Gravity.CENTER);
        cell.addView(freq, matchWrap());
        TextView emptyBall = label("··", 12, MUTED, true);
        emptyBall.setGravity(Gravity.CENTER);
        emptyBall.setBackground(rounded(PANEL, 100, BORDER));
        FrameLayout holder = new FrameLayout(this);
        holder.addView(emptyBall, new FrameLayout.LayoutParams(
                dp(34), dp(34), Gravity.CENTER));
        holder.addView(cell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        applyStatCell(cell, ballView, tag, freq, 0, stars, profile, false);
        return new PreviewSlot(holder, cell, ballView, tag, freq, emptyBall, stars);
    }

    private void updateManualPreviewRow(PreviewSlot[] slots, List<Integer> selected,
                                        FrequencyProfile profile) {
        for (int i = 0; i < slots.length; i++) {
            PreviewSlot slot = slots[i];
            if (i < selected.size()) {
                slot.empty.setVisibility(View.GONE);
                slot.cell.setVisibility(View.VISIBLE);
                applyStatCell(slot.cell, slot.ball, slot.tag, slot.freq,
                        selected.get(i), slot.stars, profile, false);
            } else {
                slot.cell.setVisibility(View.GONE);
                slot.empty.setVisibility(View.VISIBLE);
            }
        }
    }

    private void addTicketSectionTitle(LinearLayout parent, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        bar.setBackground(rounded(GOLD, 2, 0));
        row.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(16)));
        TextView text = label(title, 14, WHITE, true);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textParams.leftMargin = dp(8);
        row.addView(text, textParams);
        parent.addView(row, matchWrap());
    }

    private void addManualBallGrid(LinearLayout parent, final boolean stars, int columns,
                                   final FrequencyProfile profile) {
        int max = stars ? 12 : 50;
        int count = stars ? 2 : 5;
        for (int start = 1; start <= max; start += columns) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int value = start; value < start + columns; value++) {
                if (value <= max) {
                    final int selectedValue = value;
                    LinearLayout cell = new LinearLayout(this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER);
                    cell.setPadding(dp(2), dp(4), dp(2), dp(4));
                    cell.setBackground(rounded(PANEL, 12, BORDER));
                    TextView choice = ball(value, stars, tempBorderColor(temperatureOf(value, stars, profile)),
                            temperatureOf(value, stars, profile) == TEMP_NEUTRAL ? 0 : 2);
                    choice.setTextSize(12);
                    cell.setMinimumHeight(dp(42));
                    cell.setClickable(true);
                    cell.setFocusable(true);
                    cell.setContentDescription(manualBallDescription(value, stars, profile));
                    cell.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            toggleManualBall(selectedValue, stars, count, profile);
                        }
                    });
                    int availableWidthDp = (int) (getResources().getDisplayMetrics().widthPixels
                            / getResources().getDisplayMetrics().density) - 52;
                    int ballSizeDp = Math.max(30, Math.min(40, availableWidthDp / 6 - 6));
                    cell.addView(choice, new LinearLayout.LayoutParams(dp(ballSizeDp), dp(ballSizeDp)));
                    int frequency = stars ? profile.starCounts[value] : profile.numberCounts[value];
                    TextView frequencyLabel = label(frequency + "x", 9, MUTED, false);
                    frequencyLabel.setGravity(Gravity.CENTER);
                    cell.addView(frequencyLabel, matchWrap());
                    row.addView(cell, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    manualBallViews.put(manualBallKey(value, stars), choice);
                    manualBallCells.put(manualBallKey(value, stars), cell);
                    updateManualBallStyle(value, stars, profile);
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                }
            }
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.topMargin = dp(2);
            parent.addView(row, rowParams);
        }
    }

    private void toggleManualBall(int value, boolean stars, int maxSelected, FrequencyProfile profile) {
        List<Integer> selection = stars ? manualStars : manualNumbers;
        if (selection.contains(value)) {
            selection.remove(Integer.valueOf(value));
        } else if (selection.size() < maxSelected) {
            selection.add(value);
            Collections.sort(selection);
        } else {
            message(stars ? "Elige solo 2 estrellas." : "Elige solo 5 números.");
            return;
        }
        updateManualBallStyle(value, stars, profile);
        renderManualCombinationPreview(profile);
        if (manualSelectionInfo != null) {
            manualSelectionInfo.setText("Números: " + manualNumbers.size() + "/5   ·   Estrellas: "
                    + manualStars.size() + "/2");
        }
        if (manualSaveButton != null) {
            boolean complete = manualNumbers.size() == 5 && manualStars.size() == 2;
            manualSaveButton.setEnabled(complete);
            manualSaveButton.setAlpha(complete ? 1f : 0.45f);
        }
    }

    private void refreshManualTicket(FrequencyProfile profile) {
        for (int value = 1; value <= 50; value++) {
            updateManualBallStyle(value, false, profile);
        }
        for (int value = 1; value <= 12; value++) {
            updateManualBallStyle(value, true, profile);
        }
        renderManualCombinationPreview(profile);
        if (manualSelectionInfo != null) {
            manualSelectionInfo.setText("Números: " + manualNumbers.size() + "/5   ·   Estrellas: "
                    + manualStars.size() + "/2");
        }
        if (manualSaveButton != null) {
            boolean complete = manualNumbers.size() == 5 && manualStars.size() == 2;
            manualSaveButton.setEnabled(complete);
            manualSaveButton.setAlpha(complete ? 1f : 0.45f);
        }
    }

    private void updateManualBallStyle(int value, boolean stars, FrequencyProfile profile) {
        TextView choice = manualBallViews.get(manualBallKey(value, stars));
        if (choice == null) {
            return;
        }
        boolean selected = (stars ? manualStars : manualNumbers).contains(value);
        int temperature = temperatureOf(value, stars, profile);
        int state = (selected ? 4 : 0) + (temperature + 1);
        if (Integer.valueOf(state).equals(choice.getTag())) {
            return;
        }
        choice.setTag(state);
        LinearLayout cellView = manualBallCells.get(manualBallKey(value, stars));
        if (cellView != null) {
            cellView.setBackground(rounded(selected ? Color.argb(46, 52, 211, 153) : PANEL, 12,
                    selected ? MATCH_COLOR : BORDER));
        }
        int fill;
        int textColor;
        if (selected) {
            fill = MATCH_COLOR;
            textColor = WHITE;
        } else if (temperature == TEMP_HOT) {
            fill = HOT_COLOR;
            textColor = WHITE;
        } else if (temperature == TEMP_COLD) {
            fill = COLD_COLOR;
            textColor = NAVY;
        } else {
            fill = stars ? GOLD : BLUE;
            textColor = stars ? NAVY : WHITE;
        }
        int border = selected ? tempBorderColor(temperature) : 0;
        choice.setBackground(rounded(fill, 100, border, selected ? 3 : 0));
        choice.setTextColor(textColor);
        choice.setContentDescription(manualBallDescription(value, stars, profile)
                + (selected ? ", seleccionada" : ", no seleccionada"));
        choice.setSelected(selected);
    }

    private String manualBallDescription(int value, boolean stars, FrequencyProfile profile) {
        int frequency = stars ? profile.starCounts[value] : profile.numberCounts[value];
        int temperature = temperatureOf(value, stars, profile);
        String status = temperature == TEMP_HOT ? "caliente"
                : temperature == TEMP_COLD ? "fría" : "neutra";
        return (stars ? "Estrella " : "Número ") + value + ", " + frequency
                + " apariciones, " + status;
    }

    private String manualBallKey(int value, boolean stars) {
        return (stars ? "S" : "N") + value;
    }

    private LinearLayout buildHistoryPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Historial de sorteos", 23, WHITE, true));
        pageLayout.addView(label("Incluye los datos base, sorteos oficiales y estado caliente/frío (" + periodMonths + "m).", 14, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 10);

        LinearLayout historyActions = new LinearLayout(this);
        historyActions.setOrientation(LinearLayout.VERTICAL);
        TextView syncButton = actionButton(
                syncing ? "Sincronizando sorteos..." : "Sincronizar sorteos oficiales",
                true, null);
        syncButton.setEnabled(!syncing);
        syncButton.setAlpha(syncing ? 0.7f : 1.0f);
        syncButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                syncDraws(false);
            }
        });
        historyActions.addView(syncButton, matchWrap());
        addGap(historyActions, 8);

        TextView officialWebButton = actionButton("🌐 Ver sorteos en la web oficial (Loterías y Apuestas)", false, null);
        historyActions.addView(officialWebButton, matchWrap());
        officialWebButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    Uri uri = Uri.parse("https://www.loteriasyapuestas.es/");
                    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                    intent.addCategory(Intent.CATEGORY_BROWSABLE);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(Intent.createChooser(intent, "Abrir web oficial"));
                } catch (Exception e) {
                    message("No se pudo abrir la página oficial.");
                }
            }
        });
        pageLayout.addView(historyActions, matchWrap());

        String lastSource = preferences.getString(LAST_SYNC_SOURCE, "");
        String lastSyncAt = preferences.getString(LAST_SYNC_AT, "");
        if (!lastSource.isEmpty()) {
            addGap(pageLayout, 8);
            pageLayout.addView(label("Última sincronización: " + lastSource
                    + (lastSyncAt.isEmpty() ? "" : " · " + lastSyncAt), 12, GOLD, false));
        } else {
            addGap(pageLayout, 8);
            pageLayout.addView(label("Fuente oficial disponible: Loterie Nationale (con respaldo Lotoideas).",
                    12, MUTED, false));
        }

        addGap(pageLayout, 10);
        List<Draw> draws = activeDraws();
        FrequencyProfile profile = cachedProfile();
        String latestDate = draws.isEmpty() ? "-" : draws.get(0).date;
        pageLayout.addView(label(draws.size() + " sorteos · últimos " + periodMonths
                + " meses (último: " + latestDate + ")", 13, MUTED, false));
        addGap(pageLayout, 8);
        addTemperatureLegend(pageLayout);

        for (final Draw draw : draws) {
            LinearLayout card = section(pageLayout);
            LinearLayout headerRow = new LinearLayout(this);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView dateText = label(draw.date + (draw.custom ? " · Añadido" : ""), 15,
                    draw.custom ? GOLD : WHITE, true);
            headerRow.addView(dateText, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (draw.custom) {
                TextView remove = label("Eliminar", 12, DANGER_COLOR, true);
                remove.setPadding(dp(8), dp(4), dp(8), dp(4));
                remove.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        customDraws.remove(draw);
                        persistCustomDraws();
                        message("Sorteo eliminado");
                        renderPage();
                    }
                });
                headerRow.addView(remove);
            }
            card.addView(headerRow, matchWrap());
            addGap(card, 10);
            addTemperatureBalls(card, draw.numbers, false, profile);
            addGap(card, 8);
            addTemperatureBalls(card, draw.stars, true, profile);
        }
        return pageLayout;
    }


    private LinearLayout buildVerifyPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Verificar apuestas guardadas", 22, WHITE, true));
        pageLayout.addView(label("Aciertos de tus combinaciones guardadas en los sorteos posteriores a cuando las guardaste.", 13, MUTED, false));
        addGap(pageLayout, 10);
        if (saved.isEmpty()) {
            LinearLayout empty = section(pageLayout);
            empty.addView(label("Todavía no tienes combinaciones guardadas. Guárdalas en Guardadas o en el boleto y aparecerán aquí para verificarlas.", 15, MUTED, false));
            return pageLayout;
        }
        List<Draw> draws = activeDraws();
        FrequencyProfile profile = cachedProfile();
        for (SavedCombination item : saved) {
            LinearLayout card = section(pageLayout);
            card.addView(label(item.label, 16, WHITE, true));
            boolean sinceSaved = !item.savedAt.isEmpty();
            addGap(card, 4);
            card.addView(label(sinceSaved
                    ? "Guardada el " + item.savedAt : "Guardada antes de esta función", 12, MUTED, false));
            addGap(card, 8);
            addTemperatureBalls(card, item.numbers, false, profile);
            addGap(card, 8);
            addTemperatureBalls(card, item.stars, true, profile);
            addGap(card, 10);
            card.addView(label(sinceSaved
                    ? "Sorteos posteriores a su guardado:"
                    : "Verificación histórica (últimos sorteos):", 12, GOLD, true));
            int listed = 0;
            for (Draw draw : draws) {
                if ((sinceSaved && draw.date.compareTo(item.savedAt) <= 0) || listed >= 8) {
                    break;
                }
                listed++;
                int numHits = countHits(item.numbers, new HashSet<>(draw.numbers));
                int starHits = countHits(item.stars, new HashSet<>(draw.stars));
                card.addView(label(draw.date + ": " + numHits + " núm. + " + starHits + " est.",
                        12, (numHits > 0 || starHits > 0) ? MATCH_COLOR : MUTED, numHits >= 2));
            }
            if (listed == 0) {
                card.addView(label("Aún no hay sorteos posteriores a cuando la guardaste.",
                        12, MUTED, false));
            }
        }
        return pageLayout;
    }

    private LinearLayout buildSavedPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Combinaciones guardadas", 23, WHITE, true));
        pageLayout.addView(label("Incluye estado caliente/frío (" + periodMonths + "m) y aciertos frente al último sorteo.", 14, MUTED, false));
        addGap(pageLayout, 12);
        if (saved.isEmpty()) {
            LinearLayout empty = section(pageLayout);
            empty.addView(label("Todavía no tienes combinaciones guardadas. Genera una y pulsa «Guardar».", 15, MUTED, false));
            return pageLayout;
        }
        List<Draw> draws = activeDraws();
        FrequencyProfile profile = cachedProfile();
        Draw latest = draws.isEmpty() ? null : draws.get(0);
        Set<Integer> latestNumbers = latest != null ? new HashSet<>(latest.numbers) : Collections.<Integer>emptySet();
        Set<Integer> latestStars = latest != null ? new HashSet<>(latest.stars) : Collections.<Integer>emptySet();

        for (int i = 0; i < saved.size(); i++) {
            final int index = i;
            final SavedCombination item = saved.get(i);
            LinearLayout card = section(pageLayout);
            card.addView(label(item.label, 16, WHITE, true));
            if (latest != null) {
                int numHits = countHits(item.numbers, latestNumbers);
                int starHits = countHits(item.stars, latestStars);
                addGap(card, 4);
                card.addView(label("Último sorteo (" + latest.date + "): " + numHits + " núm. + " + starHits + " est.",
                        12, (numHits > 0 || starHits > 0) ? MATCH_COLOR : MUTED, numHits >= 2));
            }
            addGap(card, 10);
            addTemperatureBalls(card, item.numbers, false, profile, latestNumbers);
            addGap(card, 8);
            addTemperatureBalls(card, item.stars, true, profile, latestStars);
            addGap(card, 12);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            TextView copy = actionButton("Copiar", false, null);
            TextView delete = actionButton("Eliminar", false, null);
            delete.setBackground(rounded(DANGER_COLOR, 12, 0));
            actions.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            delParams.leftMargin = dp(8);
            actions.addView(delete, delParams);
            card.addView(actions, matchWrap());

            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    copyCombination(new Combination(item.numbers, item.stars));
                }
            });
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    saved.remove(index);
                    persistSavedCombinations();
                    renderPage();
                }
            });
        }
        return pageLayout;
    }

    private void showAddDrawDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(14), dp(20), dp(8));

        final EditText dateInput = dialogInput("Fecha (AAAA-MM-DD)",
                new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()),
                InputType.TYPE_CLASS_TEXT);
        final EditText numbersInput = dialogInput("5 números (ej: 4 15 23 38 49)", "",
                InputType.TYPE_CLASS_TEXT);
        final EditText starsInput = dialogInput("2 estrellas (ej: 2 9)", "",
                InputType.TYPE_CLASS_TEXT);

        form.addView(dateInput);
        addGap(form, 10);
        form.addView(numbersInput);
        addGap(form, 10);
        form.addView(starsInput);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Nuevo sorteo")
                .setView(form)
                .setPositiveButton("Guardar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface dialogInterface) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        String date = dateInput.getText().toString().trim();
                        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                            dateInput.setError("Usa formato AAAA-MM-DD");
                            return;
                        }
                        List<Integer> nums = parseDistinctValues(numbersInput.getText().toString(), 5, 1, 50);
                        if (nums == null) {
                            numbersInput.setError("Introduce 5 números distintos entre 1 y 50");
                            return;
                        }
                        List<Integer> stars = parseDistinctValues(starsInput.getText().toString(), 2, 1, 12);
                        if (stars == null) {
                            starsInput.setError("Introduce 2 estrellas distintas entre 1 y 12");
                            return;
                        }
                        customDraws.add(new Draw(date, nums, stars, true));
                        persistCustomDraws();
                        dialog.dismiss();
                        message("Sorteo añadido");
                        renderPage();
                    }
                });
            }
        });
        dialog.show();
    }

    private EditText dialogInput(String hint, String initial, int inputType) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(initial);
        input.setInputType(inputType);
        input.setSingleLine(true);
        return input;
    }

    private List<Integer> parseDistinctValues(String raw, int expectedCount, int min, int max) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        String[] parts = trimmed.split("[,;\\s-]+");
        List<Integer> result = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            try {
                int val = Integer.parseInt(part);
                if (val < min || val > max || !seen.add(val)) {
                    return null;
                }
                result.add(val);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (result.size() != expectedCount) {
            return null;
        }
        Collections.sort(result);
        return result;
    }

    private void addPeriodPicker(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView six = actionButton("6 meses", periodMonths == 6, null);
        TextView three = actionButton("3 meses", periodMonths == 3, null);
        row.addView(six, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams threeParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        threeParams.leftMargin = dp(8);
        row.addView(three, threeParams);
        six.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { periodMonths = 6; renderPage(); }
        });
        three.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { periodMonths = 3; renderPage(); }
        });
        parent.addView(row, matchWrap());
    }

    private void addBetCountPicker(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 1; i <= 5; i++) {
            final int count = i;
            TextView option = actionButton(String.valueOf(count), betCount == count, null);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 1) {
                params.leftMargin = dp(6);
            }
            option.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    betCount = count;
                    renderPage();
                }
            });
            row.addView(option, params);
        }
        parent.addView(row, matchWrap());
    }

    private void addCriteriaGrid(LinearLayout parent) {
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.addView(buildCriterionCard("Más frecuentes",
                "Top " + HOT_LIMIT_NUMBERS + " núm. y " + HOT_LIMIT_STARS + " est. calientes"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams topRightParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        topRightParams.leftMargin = dp(8);
        topRow.addView(buildCriterionCard("Menos frecuentes",
                "Top " + COLD_LIMIT_NUMBERS + " núm. y " + COLD_LIMIT_STARS + " est. frías"),
                topRightParams);
        parent.addView(topRow, matchWrap());

        addGap(parent, 8);

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.addView(buildCriterionCard("Mixta 80/20",
                "4 cal. + 1 fría y 1+1 est."),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams bottomRightParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        bottomRightParams.leftMargin = dp(8);
        bottomRow.addView(buildCriterionCard("Aleatoria",
                "Números al azar con su temp."),
                bottomRightParams);
        parent.addView(bottomRow, matchWrap());
    }

    private LinearLayout buildCriterionCard(final String method, String subtitle) {
        boolean selected = method.equals(generatedMethod) && !generatedBets.isEmpty();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(selected ? PANEL_ALT : PANEL, 14, selected ? GOLD : BORDER, selected ? 2 : 1));
        card.setClickable(true);
        card.setFocusable(true);

        card.addView(label(method, 15, selected ? GOLD : WHITE, true));
        addGap(card, 4);
        TextView desc = label(subtitle, 12, MUTED, false);
        desc.setMinLines(2);
        card.addView(desc, matchWrap());
        addGap(card, 10);

        TextView badge = label("Generar", 12, selected ? NAVY : WHITE, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(10), dp(6), dp(10), dp(6));
        badge.setBackground(rounded(selected ? GOLD : BLUE, 10, 0));
        card.addView(badge, matchWrap());

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                generate(method);
            }
        });
        return card;
    }


    private void generate(String method) {
        List<Draw> draws = activeDraws();
        if (draws.isEmpty()) {
            message("No hay sorteos disponibles para calcular frecuencias.");
            return;
        }
        FrequencyProfile profile = cachedProfile();
        generatedBets.clear();
        for (int i = 0; i < betCount; i++) {
            Combination candidate = null;
            for (int attempt = 0; attempt < 25; attempt++) {
                candidate = generateSingle(method, profile);
                if (!containsCombination(generatedBets, candidate)) {
                    break;
                }
            }
            generatedBets.add(candidate);
        }
        generatedMethod = method;
        generatedLabel = method + " · " + periodMonths + " meses";
        pendingScrollToResults = true;
        renderPage();
    }

    private Combination generateSingle(String method, FrequencyProfile profile) {
        List<Integer> numbers;
        List<Integer> stars;
        if ("Aleatoria".equals(method)) {
            numbers = randomValues(50, 5);
            stars = randomValues(12, 2);
        } else if ("Mixta 80/20".equals(method)) {
            numbers = pickSplit(profile.hotNumbers, profile.coldNumbers, 4, 1);
            stars = pickSplit(profile.hotStars, profile.coldStars, 1, 1);
        } else if ("Más frecuentes".equals(method)) {
            numbers = pickFromPool(profile.hotNumbers, 5);
            stars = pickFromPool(profile.hotStars, 2);
        } else {
            numbers = pickFromPool(profile.coldNumbers, 5);
            stars = pickFromPool(profile.coldStars, 2);
        }
        return new Combination(numbers, stars);
    }

    private boolean containsCombination(List<Combination> list, Combination candidate) {
        for (Combination item : list) {
            if (item.numbers.equals(candidate.numbers) && item.stars.equals(candidate.stars)) {
                return true;
            }
        }
        return false;
    }

    private List<Integer> pickFromPool(Set<Integer> pool, int amount) {
        List<Integer> copy = new ArrayList<>(pool);
        Collections.shuffle(copy);
        List<Integer> chosen = new ArrayList<>(copy.subList(0, Math.min(amount, copy.size())));
        Collections.sort(chosen);
        return chosen;
    }

    private List<Integer> pickSplit(Set<Integer> hotPool, Set<Integer> coldPool,
                                    int hotAmount, int coldAmount) {
        List<Integer> hot = new ArrayList<>(hotPool);
        List<Integer> cold = new ArrayList<>(coldPool);
        Collections.shuffle(hot);
        Collections.shuffle(cold);
        List<Integer> chosen = new ArrayList<>();
        for (int i = 0; i < hotAmount && i < hot.size(); i++) {
            chosen.add(hot.get(i));
        }
        for (int i = 0; i < coldAmount && i < cold.size(); i++) {
            int candidate = cold.get(i);
            if (!chosen.contains(candidate)) {
                chosen.add(candidate);
            }
        }
        Collections.sort(chosen);
        return chosen;
    }

    private FrequencyProfile buildProfile(List<Draw> draws) {
        Counts counts = count(draws);
        FrequencyProfile profile = new FrequencyProfile(counts.numbers, counts.stars);
        profile.rankedNumbersDesc.addAll(rankedValues(counts.numbers, 50, 50, true));
        profile.rankedStarsDesc.addAll(rankedValues(counts.stars, 12, 12, true));

        int hotNumCount = Math.min(HOT_LIMIT_NUMBERS, profile.rankedNumbersDesc.size());
        int coldNumStart = Math.max(hotNumCount, profile.rankedNumbersDesc.size() - COLD_LIMIT_NUMBERS);
        profile.hotNumbers.addAll(profile.rankedNumbersDesc.subList(0, hotNumCount));
        profile.coldNumbers.addAll(profile.rankedNumbersDesc.subList(coldNumStart, profile.rankedNumbersDesc.size()));

        int hotStarCount = Math.min(HOT_LIMIT_STARS, profile.rankedStarsDesc.size());
        int coldStarStart = Math.max(hotStarCount, profile.rankedStarsDesc.size() - COLD_LIMIT_STARS);
        profile.hotStars.addAll(profile.rankedStarsDesc.subList(0, hotStarCount));
        profile.coldStars.addAll(profile.rankedStarsDesc.subList(coldStarStart, profile.rankedStarsDesc.size()));
        return profile;
    }

    private int temperatureOf(int value, boolean star, FrequencyProfile profile) {
        if (star) {
            if (profile.hotStars.contains(value)) {
                return TEMP_HOT;
            }
            if (profile.coldStars.contains(value)) {
                return TEMP_COLD;
            }
            return TEMP_NEUTRAL;
        }
        if (profile.hotNumbers.contains(value)) {
            return TEMP_HOT;
        }
        if (profile.coldNumbers.contains(value)) {
            return TEMP_COLD;
        }
        return TEMP_NEUTRAL;
    }

    private String buildTemperatureSummary(Combination combo, FrequencyProfile profile) {
        int hot = 0;
        int cold = 0;
        int neutral = 0;
        for (Integer n : combo.numbers) {
            int temp = temperatureOf(n, false, profile);
            if (temp == TEMP_HOT) hot++;
            else if (temp == TEMP_COLD) cold++;
            else neutral++;
        }
        for (Integer s : combo.stars) {
            int temp = temperatureOf(s, true, profile);
            if (temp == TEMP_HOT) hot++;
            else if (temp == TEMP_COLD) cold++;
            else neutral++;
        }
        return "Resumen (" + periodMonths + "m): " + hot + " calientes · " + neutral + " medios · " + cold + " fríos";
    }

    private void addTemperatureLegend(LinearLayout parent) {
        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        legend.addView(legendPill("CALIENTE", HOT_COLOR, HOT_BG));
        legend.addView(new View(this), new LinearLayout.LayoutParams(dp(8), 1));
        legend.addView(legendPill("MEDIO", MUTED, PANEL));
        legend.addView(new View(this), new LinearLayout.LayoutParams(dp(8), 1));
        legend.addView(legendPill("FRÍO", COLD_COLOR, COLD_BG));
        parent.addView(legend, matchWrap());
    }

    private TextView legendPill(String text, int color, int bgColor) {
        TextView pill = label(text, 10, color, true);
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        pill.setBackground(rounded(bgColor, 8, color));
        return pill;
    }

    private void addTemperatureBalls(LinearLayout parent, List<Integer> values, boolean stars,
                                     FrequencyProfile profile) {
        addTemperatureBalls(parent, values, stars, profile, Collections.<Integer>emptySet());
    }

    private void addTemperatureBalls(LinearLayout parent, List<Integer> values, boolean stars,
                                     FrequencyProfile profile, Set<Integer> matchedValues) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < values.size(); i++) {
            int value = values.get(i);
            boolean matched = matchedValues.contains(value);

            LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) {
                cellParams.leftMargin = dp(4);
            }
            row.addView(statBallCell(value, stars, profile, matched), cellParams);
        }
        parent.addView(row, matchWrap());
    }

    private LinearLayout statBallCell(int value, boolean stars, FrequencyProfile profile,
                                      boolean matched) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(2), dp(5), dp(2), dp(5));
        int ballSize = stars ? dp(36) : dp(34);
        TextView ballView = ball(value, stars, 0, 0);
        cell.addView(ballView, new LinearLayout.LayoutParams(ballSize, ballSize));
        TextView tag = label("", 9, MUTED, true);
        tag.setSingleLine(true);
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tagParams = matchWrap();
        tagParams.topMargin = dp(5);
        cell.addView(tag, tagParams);
        TextView freq = label("", 10, WHITE, false);
        freq.setGravity(Gravity.CENTER);
        cell.addView(freq, matchWrap());
        applyStatCell(cell, ballView, tag, freq, value, stars, profile, matched);
        return cell;
    }

    private void applyStatCell(LinearLayout cell, TextView ballView, TextView tag, TextView freq,
                               int value, boolean stars, FrequencyProfile profile, boolean matched) {
        int temp = temperatureOf(value, stars, profile);
        int count = stars ? profile.starCounts[value] : profile.numberCounts[value];
        int cardBg = temp == TEMP_HOT ? HOT_BG : (temp == TEMP_COLD ? COLD_BG : PANEL);
        int cardStroke = matched ? MATCH_COLOR : (temp == TEMP_NEUTRAL ? BORDER : tempBorderColor(temp));
        cell.setBackground(rounded(cardBg, 12, cardStroke));
        ballView.setText(String.format(Locale.ROOT, "%02d", value));
        ballView.setBackground(rounded(stars ? GOLD : BLUE, 100,
                matched ? MATCH_COLOR : tempBorderColor(temp),
                (matched || temp != TEMP_NEUTRAL) ? 2 : 0));
        String tagText = temp == TEMP_HOT ? "Caliente" : (temp == TEMP_COLD ? "Frío" : "Medio");
        int tagColor = temp == TEMP_HOT ? HOT_COLOR : (temp == TEMP_COLD ? COLD_COLOR : MUTED);
        tag.setText(tagText);
        tag.setTextColor(tagColor);
        freq.setText(count + "x");
    }

    private int tempBorderColor(int temp) {
        if (temp == TEMP_HOT) {
            return HOT_COLOR;
        }
        if (temp == TEMP_COLD) {
            return COLD_COLOR;
        }
        return 0;
    }

    private int countHits(List<Integer> values, Set<Integer> reference) {
        int hits = 0;
        for (Integer value : values) {
            if (reference.contains(value)) {
                hits++;
            }
        }
        return hits;
    }

    private void copyCombination(Combination combo) {
        copyCombinations(Collections.singletonList(combo));
    }

    private void copyCombinations(List<Combination> combos) {
        StringBuilder text = new StringBuilder();
        for (int c = 0; c < combos.size(); c++) {
            Combination combo = combos.get(c);
            if (c > 0) {
                text.append("\n");
            }
            if (combos.size() > 1) {
                text.append("Apuesta ").append(c + 1).append(": ");
            } else {
                text.append("EuroMillón -> ");
            }
            text.append("Números: ");
            for (int i = 0; i < combo.numbers.size(); i++) {
                if (i > 0) text.append(" ");
                text.append(String.format(Locale.ROOT, "%02d", combo.numbers.get(i)));
            }
            text.append(" | Estrellas: ");
            for (int i = 0; i < combo.stars.size(); i++) {
                if (i > 0) text.append(" ");
                text.append(String.format(Locale.ROOT, "%02d", combo.stars.get(i)));
            }
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("EuroMillón", text.toString()));
            message(combos.size() == 1
                    ? "Combinación copiada al portapapeles"
                    : combos.size() + " apuestas copiadas al portapapeles");
        }
    }

    private List<Integer> rankedValues(final int[] frequencies, int range, int amount,
                                       final boolean hottest) {
        List<Integer> values = new ArrayList<>();
        for (int i = 1; i <= range; i++) {
            values.add(i);
        }
        Collections.sort(values, new Comparator<Integer>() {
            @Override
            public int compare(Integer left, Integer right) {
                int byFrequency = hottest
                        ? Integer.compare(frequencies[right], frequencies[left])
                        : Integer.compare(frequencies[left], frequencies[right]);
                return byFrequency != 0 ? byFrequency : Integer.compare(left, right);
            }
        });
        return new ArrayList<>(values.subList(0, Math.min(amount, values.size())));
    }

    private List<Integer> randomValues(int range, int amount) {
        List<Integer> values = new ArrayList<>();
        for (int i = 1; i <= range; i++) {
            values.add(i);
        }
        Collections.shuffle(values);
        List<Integer> chosen = new ArrayList<>(values.subList(0, amount));
        Collections.sort(chosen);
        return chosen;
    }

    private List<Draw> activeDraws() {
        if (!drawsCacheDirty && cachedDraws != null && cachedDrawsPeriod == periodMonths) {
            return cachedDraws;
        }
        Map<String, Draw> byDate = new HashMap<>();
        List<Draw> base = periodMonths == 3 ? baseDraws3m : baseDraws6m;
        for (Draw draw : base) {
            byDate.put(draw.date, draw);
        }
        if (periodMonths == 6) {
            for (Draw draw : baseDraws3m) {
                if (!byDate.containsKey(draw.date)) {
                    byDate.put(draw.date, draw);
                }
            }
        }
        for (Draw draw : syncedDraws) {
            byDate.put(draw.date, draw);
        }
        for (Draw draw : customDraws) {
            byDate.put(draw.date, draw);
        }
        List<Draw> merged = new ArrayList<>(byDate.values());
        Collections.sort(merged, new Comparator<Draw>() {
            @Override
            public int compare(Draw left, Draw right) {
                return right.date.compareTo(left.date);
            }
        });
        if (merged.isEmpty()) {
            return merged;
        }
        String cutoff = subtractMonths(merged.get(0).date, periodMonths);
        List<Draw> filtered = new ArrayList<>();
        for (Draw draw : merged) {
            if (cutoff == null || draw.date.compareTo(cutoff) >= 0) {
                filtered.add(draw);
            }
        }
        cachedDraws = filtered;
        cachedDrawsPeriod = periodMonths;
        cachedProfile = null;
        drawsCacheDirty = false;
        return filtered;
    }

    private FrequencyProfile cachedProfile() {
        if (cachedProfile == null) {
            cachedProfile = buildProfile(activeDraws());
        }
        return cachedProfile;
    }

    private void invalidateDrawsCache() {
        drawsCacheDirty = true;
        cachedProfile = null;
    }

    private String subtractMonths(String isoDate, int months) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        fmt.setLenient(false);
        try {
            Date parsed = fmt.parse(isoDate);
            if (parsed == null) {
                return null;
            }
            Calendar cal = Calendar.getInstance(Locale.ROOT);
            cal.setTime(parsed);
            cal.add(Calendar.MONTH, -months);
            return fmt.format(cal.getTime());
        } catch (ParseException ignored) {
            return null;
        }
    }

    private Counts count(List<Draw> draws) {
        Counts counts = new Counts();
        for (Draw draw : draws) {
            for (Integer number : draw.numbers) {
                counts.numbers[number]++;
            }
            for (Integer star : draw.stars) {
                counts.stars[star]++;
            }
        }
        return counts;
    }

    private List<Draw> readDraws(String assetName, boolean custom) {
        try {
            InputStream input = getAssets().open(assetName);
            BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }
            reader.close();
            JSONArray array = new JSONArray(json.toString());
            List<Draw> draws = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                draws.add(new Draw(item.getString("fecha"),
                        readNumberArray(item.getJSONArray("numeros")),
                        readNumberArray(item.getJSONArray("estrellas")), custom));
            }
            return draws;
        } catch (IOException | JSONException exception) {
            throw new IllegalStateException("No se pudo leer el historial " + assetName, exception);
        }
    }

    private void readSyncedDraws() {
        readDrawsFromPrefs(SYNCED_DRAWS, false, syncedDraws,
                "No se pudieron cargar los sorteos sincronizados.");
    }

    private void persistSyncedDraws() {
        persistDrawsToPrefs(SYNCED_DRAWS, syncedDraws);
        invalidateDrawsCache();
    }

    private void readCustomDraws() {
        readDrawsFromPrefs(CUSTOM_DRAWS, true, customDraws,
                "No se pudieron cargar los sorteos manuales.");
    }

    private void persistCustomDraws() {
        persistDrawsToPrefs(CUSTOM_DRAWS, customDraws);
        invalidateDrawsCache();
    }

    private void readDrawsFromPrefs(String key, boolean custom, List<Draw> target, String errorMessage) {
        target.clear();
        String json = preferences.getString(key, "[]");
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                target.add(new Draw(item.getString("fecha"),
                        readNumberArray(item.getJSONArray("numeros")),
                        readNumberArray(item.getJSONArray("estrellas")), custom));
            }
        } catch (JSONException exception) {
            throw new IllegalStateException(errorMessage, exception);
        }
    }

    private void persistDrawsToPrefs(String key, List<Draw> source) {
        JSONArray array = new JSONArray();
        for (Draw draw : source) {
            JSONObject item = new JSONObject();
            try {
                item.put("fecha", draw.date);
                item.put("numeros", new JSONArray(draw.numbers));
                item.put("estrellas", new JSONArray(draw.stars));
                array.put(item);
            } catch (JSONException exception) {
                throw new IllegalStateException("No se pudo guardar el sorteo.", exception);
            }
        }
        if (!preferences.edit().putString(key, array.toString()).commit()) {
            throw new IllegalStateException("No se pudieron guardar los sorteos en el dispositivo.");
        }
    }

    private void syncDraws(final boolean silent) {
        if (syncing) {
            return;
        }
        syncing = true;
        if (!silent && page == PAGE_HISTORY) {
            renderPage();
        }
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<Draw> fetched = null;
                String sourceName = null;
                try {
                    fetched = fetchFromOfficialApi();
                    if (!fetched.isEmpty()) {
                        sourceName = "Loterie Nationale (oficial)";
                    }
                } catch (Exception ignored) {
                    fetched = null;
                }
                if (fetched == null || fetched.isEmpty()) {
                    try {
                        fetched = fetchFromFallbackCsv();
                        if (!fetched.isEmpty()) {
                            sourceName = "Lotoideas (respaldo)";
                        }
                    } catch (Exception ignored) {
                        fetched = null;
                    }
                }
                final List<Draw> resultDraws = fetched;
                final String finalSource = sourceName;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        syncing = false;
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (resultDraws != null && !resultDraws.isEmpty()) {
                            syncedDraws.clear();
                            syncedDraws.addAll(resultDraws);
                            persistSyncedDraws();
                            String now = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date());
                            preferences.edit()
                                    .putString(LAST_SYNC_SOURCE, finalSource)
                                    .putString(LAST_SYNC_AT, now)
                                    .apply();
                            if (!silent) {
                                message("Sincronizados " + resultDraws.size() + " sorteos (" + finalSource + ")");
                            }
                            if (!showingPin) {
                                renderPage();
                            }
                        } else {
                            if (!silent) {
                                message("No se pudo sincronizar. Revisa tu conexión a internet.");
                            }
                            if (!showingPin && page == PAGE_HISTORY) {
                                renderPage();
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private List<Draw> fetchFromOfficialApi() throws IOException, JSONException {
        String body = httpGet(OFFICIAL_API_URL, "application/json");
        JSONObject root = new JSONObject(body);
        JSONArray array = root.optJSONArray("draws");
        List<Draw> result = new ArrayList<>();
        if (array == null) {
            return result;
        }
        SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        dateFmt.setTimeZone(TimeZone.getTimeZone("Europe/Brussels"));
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null || !item.has("drawTime")) {
                continue;
            }
            JSONObject resultsObj = null;
            if (item.has("results")) {
                Object rawResults = item.get("results");
                if (rawResults instanceof JSONArray) {
                    JSONArray arr = (JSONArray) rawResults;
                    if (arr.length() > 0) {
                        resultsObj = arr.optJSONObject(0);
                    }
                } else if (rawResults instanceof JSONObject) {
                    resultsObj = (JSONObject) rawResults;
                }
            }
            if (resultsObj == null) {
                continue;
            }
            JSONArray primary = resultsObj.optJSONArray("primary");
            JSONArray secondary = resultsObj.optJSONArray("secondary");
            if (primary == null || secondary == null) {
                continue;
            }
            String date = dateFmt.format(new Date(item.getLong("drawTime")));
            List<Integer> nums = parseJsonIntList(primary, 5, 1, 50);
            List<Integer> stars = parseJsonIntList(secondary, 2, 1, 12);
            if (nums != null && stars != null) {
                result.add(new Draw(date, nums, stars, false));
            }
        }
        Collections.sort(result, new Comparator<Draw>() {
            @Override
            public int compare(Draw left, Draw right) {
                return right.date.compareTo(left.date);
            }
        });
        return result;
    }

    private List<Draw> fetchFromFallbackCsv() throws IOException {
        String body = httpGet(FALLBACK_CSV_URL, "text/csv,text/plain,*/*");
        String[] lines = body.split("\\r?\\n");
        List<Draw> result = new ArrayList<>();
        for (String line : lines) {
            if (result.size() >= 65) {
                break;
            }
            String[] cols = line.split(",");
            if (cols.length < 9) {
                continue;
            }
            String[] dmy = cols[0].trim().split("/");
            if (dmy.length != 3) {
                continue;
            }
            try {
                int day = Integer.parseInt(dmy[0].trim());
                int month = Integer.parseInt(dmy[1].trim());
                int year = Integer.parseInt(dmy[2].trim());
                if (year < 2004 || month < 1 || month > 12 || day < 1 || day > 31) {
                    continue;
                }
                String isoDate = String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, day);
                List<Integer> nums = parseDistinctRange(cols, 1, 5, 1, 50);
                List<Integer> stars = parseDistinctRange(cols, 7, 2, 1, 12);
                if (nums != null && stars != null) {
                    result.add(new Draw(isoDate, nums, stars, false));
                }
            } catch (NumberFormatException ignored) {
                // Skip header or malformed lines.
            }
        }
        return result;
    }

    private List<Integer> parseJsonIntList(JSONArray source, int expectedCount, int min, int max) {
        if (source.length() != expectedCount) {
            return null;
        }
        List<Integer> values = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < source.length(); i++) {
            try {
                int val = Integer.parseInt(source.getString(i).trim());
                if (val < min || val > max || !seen.add(val)) {
                    return null;
                }
                values.add(val);
            } catch (Exception ignored) {
                return null;
            }
        }
        Collections.sort(values);
        return values;
    }

    private List<Integer> parseDistinctRange(String[] cols, int start, int count, int min, int max) {
        List<Integer> values = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < count; i++) {
            int val = Integer.parseInt(cols[start + i].trim());
            if (val < min || val > max || !seen.add(val)) {
                return null;
            }
            values.add(val);
        }
        Collections.sort(values);
        return values;
    }

    private String httpGet(String rawUrl, String accept) throws IOException {
        String currentUrl = rawUrl;
        int redirects = 0;
        while (redirects < 5) {
            URL url = new URL(currentUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            try {
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "EuroMillon-Android/" + APP_VERSION);
                conn.setRequestProperty("Accept", accept);
                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_MOVED_PERM
                        || code == HttpURLConnection.HTTP_MOVED_TEMP
                        || code == HttpURLConnection.HTTP_SEE_OTHER
                        || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    if (loc != null && !loc.isEmpty()) {
                        URL base = new URL(currentUrl);
                        currentUrl = new URL(base, loc).toExternalForm();
                        redirects++;
                        continue;
                    }
                }
                if (code < 200 || code >= 300) {
                    throw new IOException("HTTP " + code);
                }
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                reader.close();
                return sb.toString();
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Demasiados redireccionamientos HTTP");
    }

    private List<Integer> readNumberArray(JSONArray source) throws JSONException {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < source.length(); i++) {
            result.add(source.getInt(i));
        }
        return result;
    }

    private void readSavedCombinations() {
        String json = preferences.getString(SAVED_COMBINATIONS, "[]");
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                saved.add(new SavedCombination(item.getString("label"),
                        readNumberArray(item.getJSONArray("numbers")),
                        readNumberArray(item.getJSONArray("stars")),
                        item.optString("saved_at", "")));
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("No se pudieron cargar las combinaciones guardadas.", exception);
        }
    }

    private void persistSavedCombinations() {
        JSONArray array = new JSONArray();
        for (SavedCombination combination : saved) {
            JSONObject item = new JSONObject();
            try {
                item.put("label", combination.label);
                item.put("numbers", new JSONArray(combination.numbers));
                item.put("stars", new JSONArray(combination.stars));
                item.put("saved_at", combination.savedAt);
                array.put(item);
            } catch (JSONException exception) {
                throw new IllegalStateException("No se pudo guardar una combinación.", exception);
            }
        }
        if (!preferences.edit().putString(SAVED_COMBINATIONS, array.toString()).commit()) {
            throw new IllegalStateException("No se pudieron guardar las combinaciones en el dispositivo.");
        }
    }









    private ScrollView scrollView(LinearLayout pageLayout) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(12), 0, dp(20));
        scroll.addView(pageLayout, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private LinearLayout pageLayout() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(14), dp(8), dp(14), dp(20));
        return layout;
    }

    private LinearLayout section(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(PANEL, 16, BORDER));
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(10);
        parent.addView(card, params);
        return card;
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        parent.addView(label(title, 17, WHITE, true));
    }

    private void addBalls(LinearLayout parent, List<Integer> values, boolean stars, FrequencyProfile profile) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (Integer value : values) {
            int strokeColor = profile != null ? tempBorderColor(temperatureOf(value, stars, profile)) : 0;
            row.addView(ball(value, stars, strokeColor, strokeColor != 0 ? 2 : 0),
                    new LinearLayout.LayoutParams(dp(36), dp(36)));
            row.addView(new View(this), new LinearLayout.LayoutParams(dp(6), 1));
        }
        parent.addView(row, matchWrap());
    }

    private TextView ball(int value, boolean star, int strokeColor, int strokeWidthDp) {
        TextView view = label(String.format(Locale.ROOT, "%02d", value), 13,
                star ? NAVY : WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(star ? GOLD : BLUE, 100, strokeColor, strokeWidthDp));
        return view;
    }

    private TextView actionButton(String title, boolean primary, Runnable action) {
        TextView button = label(title, 14, primary ? NAVY : WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        button.setMinHeight(dp(44));
        button.setBackground(rounded(primary ? GOLD : BLUE, 12, 0));
        if (action != null) {
            button.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) { action.run(); }
            });
        }
        return button;
    }

    private TextView label(String value, int sizeSp, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sizeSp);
        text.setTextColor(color);
        if (bold) {
            text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return text;
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeColor) {
        return rounded(color, radiusDp, strokeColor, 1);
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeColor, int strokeWidthDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0 && strokeWidthDp > 0) {
            drawable.setStroke(dp(strokeWidthDp), strokeColor);
        }
        return drawable;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void addGap(LinearLayout parent, int heightDp) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void message(String value) {
        Toast.makeText(this, value, Toast.LENGTH_SHORT).show();
    }

    private static final class PreviewSlot {
        final FrameLayout holder;
        final LinearLayout cell;
        final TextView ball;
        final TextView tag;
        final TextView freq;
        final TextView empty;
        final boolean stars;

        PreviewSlot(FrameLayout holder, LinearLayout cell, TextView ball, TextView tag,
                    TextView freq, TextView empty, boolean stars) {
            this.holder = holder;
            this.cell = cell;
            this.ball = ball;
            this.tag = tag;
            this.freq = freq;
            this.empty = empty;
            this.stars = stars;
        }
    }

    private static final class Draw {
        final String date;
        final List<Integer> numbers;
        final List<Integer> stars;
        final boolean custom;

        Draw(String date, List<Integer> numbers, List<Integer> stars, boolean custom) {
            this.date = date;
            this.numbers = numbers;
            this.stars = stars;
            this.custom = custom;
        }
    }

    private static final class Counts {
        final int[] numbers = new int[51];
        final int[] stars = new int[13];
    }

    private static final class FrequencyProfile {
        final int[] numberCounts;
        final int[] starCounts;
        final List<Integer> rankedNumbersDesc = new ArrayList<>();
        final List<Integer> rankedStarsDesc = new ArrayList<>();
        final Set<Integer> hotNumbers = new HashSet<>();
        final Set<Integer> coldNumbers = new HashSet<>();
        final Set<Integer> hotStars = new HashSet<>();
        final Set<Integer> coldStars = new HashSet<>();

        FrequencyProfile(int[] numberCounts, int[] starCounts) {
            this.numberCounts = numberCounts;
            this.starCounts = starCounts;
        }
    }

    private static final class Combination {
        final List<Integer> numbers;
        final List<Integer> stars;

        Combination(List<Integer> numbers, List<Integer> stars) {
            this.numbers = numbers;
            this.stars = stars;
        }
    }

    private static final class SavedCombination {
        final String label;
        final List<Integer> numbers;
        final List<Integer> stars;
        final String savedAt;

        SavedCombination(String label, List<Integer> numbers, List<Integer> stars) {
            this(label, numbers, stars,
                    new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()));
        }

        SavedCombination(String label, List<Integer> numbers, List<Integer> stars, String savedAt) {
            this.label = label;
            this.numbers = numbers;
            this.stars = stars;
            this.savedAt = savedAt;
        }
    }
}
