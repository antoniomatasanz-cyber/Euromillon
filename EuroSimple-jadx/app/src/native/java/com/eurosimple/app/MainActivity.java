package com.eurosimple.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class MainActivity extends Activity {
    private static final String APP_VERSION = "v1.3";
    private static final String PREFS = "euromillon_local";
    private static final String PIN_SALT = "pin_salt";
    private static final String PIN_HASH = "pin_hash";
    private static final String PIN_ENABLED = "pin_enabled";
    private static final String SAVED_COMBINATIONS = "saved_combinations";
    private static final String CUSTOM_DRAWS = "custom_draws";

    private static final int HOT_LIMIT_NUMBERS = 12;
    private static final int COLD_LIMIT_NUMBERS = 12;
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
    private static final int PAGE_HISTORY = 1;
    private static final int PAGE_STATS = 2;
    private static final int PAGE_SAVED = 3;

    private static final int TEMP_COLD = -1;
    private static final int TEMP_NEUTRAL = 0;
    private static final int TEMP_HOT = 1;

    private SharedPreferences preferences;
    private List<Draw> baseDraws3m;
    private List<Draw> baseDraws6m;
    private final List<Draw> customDraws = new ArrayList<>();
    private final List<SavedCombination> saved = new ArrayList<>();
    private FrameLayout content;
    private LinearLayout navigation;
    private int page = PAGE_GENERATE;
    private int periodMonths = 6;
    private int betCount = 1;
    private final List<Combination> generatedBets = new ArrayList<>();
    private String generatedMethod = "";
    private String generatedLabel = "";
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
        readCustomDraws();
        readSavedCombinations();
        showPresentation();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isPinEnabled()) {
                    enterMainApp();
                } else {
                    showPinScreen(!hasPin());
                }
            }
        }, 700);
    }

    @Override
    protected void onStop() {
        if (authenticated && !showingPin && isPinEnabled() && hasPin()) {
            requireUnlockOnResume = true;
        }
        super.onStop();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (requireUnlockOnResume && authenticated && isPinEnabled() && hasPin()) {
            requireUnlockOnResume = false;
            showPinScreen(false);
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

    private void showPinScreen(final boolean setup) {
        showingPin = true;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(28), dp(24), dp(28), dp(24));
        layout.setBackgroundColor(NAVY);

        TextView title = label(setup ? "Crea tu PIN" : "Introduce tu PIN", 27, WHITE, true);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, matchWrap());
        TextView hint = label(setup
                ? "Elige un PIN de 4 a 8 cifras para proteger el acceso."
                : "El PIN se solicita al abrir o volver a la app.", 14, MUTED, false);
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

        final boolean[] visible = {false};
        final TextView toggleVisibility = actionButton("Mostrar PIN", false, null);
        LinearLayout.LayoutParams toggleParams = matchWrap();
        toggleParams.topMargin = dp(10);
        layout.addView(toggleVisibility, toggleParams);
        toggleVisibility.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                visible[0] = !visible[0];
                applyPinVisibility(pin, visible[0]);
                if (confirmation != null) {
                    applyPinVisibility(confirmation, visible[0]);
                }
                toggleVisibility.setText(visible[0] ? "Ocultar PIN" : "Mostrar PIN");
            }
        });

        TextView enter = actionButton(setup ? "Guardar PIN" : "Entrar", true, null);
        LinearLayout.LayoutParams enterParams = matchWrap();
        enterParams.topMargin = dp(16);
        layout.addView(enter, enterParams);
        enter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String value = pin.getText().toString();
                if (setup) {
                    if (!isValidPin(value)) {
                        message("El PIN debe tener entre 4 y 8 cifras.");
                    } else if (!value.equals(confirmation.getText().toString())) {
                        confirmation.setError("Los PIN no coinciden");
                    } else {
                        setPinEnabled(true);
                        storePin(value);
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

        if (setup) {
            TextView skip = actionButton("Usar sin PIN", false, null);
            LinearLayout.LayoutParams skipParams = matchWrap();
            skipParams.topMargin = dp(10);
            layout.addView(skip, skipParams);
            skip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    setPinEnabled(false);
                    enterMainApp();
                }
            });
        }
        setContentView(layout);
    }

    private void showChangePinScreen() {
        showingPin = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(NAVY);
        root.setFitsSystemWindows(true);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(24));

        final boolean currentlyHasPin = hasPin();
        final boolean currentlyEnabled = isPinEnabled() && currentlyHasPin;

        TextView title = label("Seguridad y PIN", 26, WHITE, true);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, matchWrap());
        TextView hint = label(currentlyEnabled
                ? "El bloqueo con PIN está activo."
                : "El bloqueo con PIN está desactivado.", 14, currentlyEnabled ? GOLD : MUTED, true);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(8);
        hintParams.bottomMargin = dp(18);
        layout.addView(hint, hintParams);

        final EditText current = currentlyHasPin ? pinField("PIN actual") : null;
        if (current != null) {
            layout.addView(current, matchWrap());
            addGap(layout, 10);
        }
        final EditText next = pinField("Nuevo PIN (4–8 cifras)");
        final EditText repeat = pinField("Repite el nuevo PIN");
        layout.addView(next, matchWrap());
        addGap(layout, 10);
        layout.addView(repeat, matchWrap());

        final boolean[] visible = {false};
        final TextView toggleVisibility = actionButton("Mostrar cifras", false, null);
        LinearLayout.LayoutParams toggleParams = matchWrap();
        toggleParams.topMargin = dp(10);
        layout.addView(toggleVisibility, toggleParams);
        toggleVisibility.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                visible[0] = !visible[0];
                if (current != null) {
                    applyPinVisibility(current, visible[0]);
                }
                applyPinVisibility(next, visible[0]);
                applyPinVisibility(repeat, visible[0]);
                toggleVisibility.setText(visible[0] ? "Ocultar cifras" : "Mostrar cifras");
            }
        });

        TextView save = actionButton(currentlyHasPin ? "Actualizar y activar PIN" : "Crear y activar PIN", true, null);
        LinearLayout.LayoutParams saveParams = matchWrap();
        saveParams.topMargin = dp(16);
        layout.addView(save, saveParams);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String newPin = next.getText().toString();
                if (current != null && !verifyPin(current.getText().toString())) {
                    current.setError("PIN actual incorrecto");
                } else if (!isValidPin(newPin)) {
                    next.setError("Usa entre 4 y 8 cifras");
                } else if (!newPin.equals(repeat.getText().toString())) {
                    repeat.setError("Los PIN no coinciden");
                } else {
                    storePin(newPin);
                    setPinEnabled(true);
                    renderMain();
                    message("PIN actualizado y activado");
                }
            }
        });

        if (currentlyHasPin) {
            TextView toggleLock = actionButton(currentlyEnabled ? "Desactivar bloqueo por PIN" : "Reactivar PIN guardado",
                    false, null);
            LinearLayout.LayoutParams lockParams = matchWrap();
            lockParams.topMargin = dp(10);
            layout.addView(toggleLock, lockParams);
            toggleLock.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    if (currentlyEnabled) {
                        if (!verifyPin(current.getText().toString())) {
                            current.setError("Introduce tu PIN actual para desactivarlo");
                            return;
                        }
                        setPinEnabled(false);
                        renderMain();
                        message("Bloqueo por PIN desactivado");
                    } else {
                        setPinEnabled(true);
                        renderMain();
                        message("Bloqueo por PIN activado");
                    }
                }
            });
        }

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

    private void applyPinVisibility(EditText field, boolean visible) {
        int pos = field.getSelectionEnd();
        field.setInputType(visible
                ? InputType.TYPE_CLASS_NUMBER
                : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
        if (pos >= 0) {
            field.setSelection(Math.min(pos, field.getText().length()));
        }
    }

    private void enterMainApp() {
        showingPin = false;
        authenticated = true;
        requireUnlockOnResume = false;
        renderMain();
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
        titleWrap.addView(label(APP_VERSION + " · " + (isPinEnabled() && hasPin() ? "PIN activo" : "Sin PIN"),
                11, MUTED, false));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = dp(10);
        header.addView(titleWrap, titleParams);
        TextView pinButton = actionButton("PIN", false, null);
        header.addView(pinButton, new LinearLayout.LayoutParams(dp(64), dp(40)));
        pinButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showChangePinScreen();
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
    }

    private void renderPage() {
        if (content == null || navigation == null) {
            return;
        }
        content.removeAllViews();
        navigation.removeAllViews();
        switch (page) {
            case PAGE_GENERATE:
                content.addView(scrollView(buildGeneratePage()));
                break;
            case PAGE_HISTORY:
                content.addView(scrollView(buildHistoryPage()));
                break;
            case PAGE_STATS:
                content.addView(scrollView(buildStatsPage()));
                break;
            case PAGE_SAVED:
                content.addView(scrollView(buildSavedPage()));
                break;
            default:
                throw new IllegalStateException("Pestaña desconocida: " + page);
        }
        String[] names = {"Generar", "Historial", "Estadísticas", "Guardadas"};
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
                    renderPage();
                }
            });
        }
    }

    private LinearLayout buildGeneratePage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Genera una combinación", 23, WHITE, true));
        pageLayout.addView(label("Elige el periodo y el criterio; cada bola se marcará como caliente, media o fría.", 14, MUTED, false));
        addGap(pageLayout, 16);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 14);
        addSectionTitle(pageLayout, "Apuestas a generar (1–5)");
        addGap(pageLayout, 8);
        addBetCountPicker(pageLayout);
        addGap(pageLayout, 18);
        addSectionTitle(pageLayout, "Criterio de generación");
        addAction(pageLayout, "Más frecuentes", "Elige entre los " + HOT_LIMIT_NUMBERS + " números y " + HOT_LIMIT_STARS + " estrellas más calientes.", new Runnable() {
            @Override public void run() { generate("Más frecuentes"); }
        });
        addAction(pageLayout, "Menos frecuentes", "Elige entre los " + COLD_LIMIT_NUMBERS + " números y " + COLD_LIMIT_STARS + " estrellas más fríos.", new Runnable() {
            @Override public void run() { generate("Menos frecuentes"); }
        });
        addAction(pageLayout, "Mixta 80/20", "4 números calientes + 1 frío, y 1 estrella caliente + 1 fría.", new Runnable() {
            @Override public void run() { generate("Mixta 80/20"); }
        });
        addAction(pageLayout, "Aleatoria", "Elige números al azar y señala cuáles son calientes o fríos.", new Runnable() {
            @Override public void run() { generate("Aleatoria"); }
        });

        if (!generatedBets.isEmpty()) {
            FrequencyProfile profile = buildProfile(activeDraws());
            addGap(pageLayout, 18);
            LinearLayout card = section(pageLayout);
            card.setBackground(rounded(PANEL_ALT, 16, BORDER));
            String heading = generatedBets.size() == 1
                    ? "Tu combinación · " + generatedLabel
                    : "Tus " + generatedBets.size() + " apuestas · " + generatedLabel;
            card.addView(label(heading, 17, WHITE, true));
            addGap(card, 10);
            addTemperatureLegend(card);

            for (int i = 0; i < generatedBets.size(); i++) {
                final int betIndex = i;
                final Combination bet = generatedBets.get(i);
                addGap(card, 14);
                LinearLayout betCard = new LinearLayout(this);
                betCard.setOrientation(LinearLayout.VERTICAL);
                betCard.setPadding(dp(10), dp(10), dp(10), dp(10));
                betCard.setBackground(rounded(NAVY, 12, BORDER));

                if (generatedBets.size() > 1) {
                    LinearLayout betHeader = new LinearLayout(this);
                    betHeader.setGravity(Gravity.CENTER_VERTICAL);
                    betHeader.addView(label("Apuesta " + (betIndex + 1), 14, GOLD, true),
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    TextView saveOne = label("Guardar", 12, WHITE, true);
                    saveOne.setPadding(dp(8), dp(4), dp(8), dp(4));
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
                    addGap(betCard, 4);
                }
                betCard.addView(label(buildTemperatureSummary(bet, profile), 12, MUTED, false));
                addGap(betCard, 10);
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
            LinearLayout buttonRow = new LinearLayout(this);
            buttonRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView save = actionButton(generatedBets.size() == 1 ? "Guardar" : "Guardar todas", true, null);
            TextView regen = actionButton(generatedBets.size() == 1 ? "Generar otra" : "Generar otras", false, null);
            TextView copy = actionButton(generatedBets.size() == 1 ? "Copiar" : "Copiar todas", false, null);
            buttonRow.addView(save, new LinearLayout.LayoutParams(0, dp(42), 1.15f));
            LinearLayout.LayoutParams regenParams = new LinearLayout.LayoutParams(0, dp(42), 1.15f);
            regenParams.leftMargin = dp(8);
            buttonRow.addView(regen, regenParams);
            LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(42), 1.0f);
            copyParams.leftMargin = dp(8);
            buttonRow.addView(copy, copyParams);
            card.addView(buttonRow, matchWrap());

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
            copy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    copyCombinations(generatedBets);
                }
            });
        }
        addGap(pageLayout, 12);
        pageLayout.addView(label("Las frecuencias describen sorteos pasados (" + activeDraws().size()
                + " sorteos en " + periodMonths + " meses) y no predicen resultados futuros.", 12, MUTED, false));
        return pageLayout;
    }

    private LinearLayout buildHistoryPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Historial de sorteos", 23, WHITE, true));
        pageLayout.addView(label("Incluye los datos base y los sorteos que añadas en el móvil.", 14, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 10);

        TextView addDrawButton = actionButton("+ Añadir sorteo manualmente", true, null);
        pageLayout.addView(addDrawButton, matchWrap());
        addDrawButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showAddDrawDialog();
            }
        });

        addGap(pageLayout, 10);
        List<Draw> draws = activeDraws();
        String latestDate = draws.isEmpty() ? "-" : draws.get(0).date;
        pageLayout.addView(label(draws.size() + " sorteos · últimos " + periodMonths
                + " meses (último: " + latestDate + ")", 13, MUTED, false));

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
            addBalls(card, draw.numbers, false, null);
            addGap(card, 6);
            addBalls(card, draw.stars, true, null);
        }
        return pageLayout;
    }

    private LinearLayout buildStatsPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Números fríos y calientes", 22, WHITE, true));
        pageLayout.addView(label("Top " + HOT_LIMIT_NUMBERS + " calientes y " + COLD_LIMIT_NUMBERS
                + " fríos en números; top " + HOT_LIMIT_STARS + " en estrellas.", 14, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        List<Draw> draws = activeDraws();
        addGap(pageLayout, 8);
        pageLayout.addView(label("Base de análisis: " + draws.size() + " sorteos (" + periodMonths + " meses)",
                13, MUTED, false));
        FrequencyProfile profile = buildProfile(draws);
        addFrequencySection(pageLayout, "Números más calientes (Top " + HOT_LIMIT_NUMBERS + ")",
                profile.numberCounts, true, HOT_LIMIT_NUMBERS, false, profile);
        addFrequencySection(pageLayout, "Números más fríos (" + COLD_LIMIT_NUMBERS + " menos frecuentes)",
                profile.numberCounts, false, COLD_LIMIT_NUMBERS, false, profile);
        addFrequencySection(pageLayout, "Estrellas más calientes (Top " + HOT_LIMIT_STARS + ")",
                profile.starCounts, true, HOT_LIMIT_STARS, true, profile);
        addFrequencySection(pageLayout, "Estrellas más frías (" + COLD_LIMIT_STARS + " menos frecuentes)",
                profile.starCounts, false, COLD_LIMIT_STARS, true, profile);
        addGap(pageLayout, 12);
        pageLayout.addView(label("Los sorteos son aleatorios: una frecuencia pasada no cambia la probabilidad futura.", 12, MUTED, false));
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
        FrequencyProfile profile = buildProfile(draws);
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
            actions.addView(copy, new LinearLayout.LayoutParams(0, dp(40), 1));
            LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(0, dp(40), 1);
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
        row.addView(six, new LinearLayout.LayoutParams(0, dp(42), 1));
        LinearLayout.LayoutParams threeParams = new LinearLayout.LayoutParams(0, dp(42), 1);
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
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(42), 1);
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

    private void addAction(LinearLayout parent, String title, String subtitle, final Runnable action) {
        LinearLayout card = section(parent);
        card.setClickable(true);
        card.setFocusable(true);
        card.addView(label(title, 16, WHITE, true));
        addGap(card, 4);
        card.addView(label(subtitle, 13, MUTED, false));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { action.run(); }
        });
    }

    private void addFrequencySection(LinearLayout parent, String title, final int[] frequencies,
                                     final boolean hottest, int limit, boolean stars,
                                     FrequencyProfile profile) {
        addGap(parent, 12);
        LinearLayout card = section(parent);
        card.addView(label(title, 17, hottest ? HOT_COLOR : COLD_COLOR, true));
        addGap(card, 10);
        List<Integer> values = stars ? profile.rankedStarsDesc : profile.rankedNumbersDesc;
        List<Integer> ordered = new ArrayList<>(values);
        if (!hottest) {
            ordered = rankedValues(frequencies, stars ? 12 : 50, stars ? 12 : 50, false);
        }
        int count = Math.min(limit, ordered.size());
        for (int start = 0; start < count; start += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = start; i < start + 4; i++) {
                if (i < count) {
                    int value = ordered.get(i);
                    LinearLayout cell = new LinearLayout(this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER);
                    int temp = temperatureOf(value, stars, profile);
                    TextView ball = ball(value, stars, tempBorderColor(temp), temp != TEMP_NEUTRAL ? 2 : 0);
                    cell.addView(ball, new LinearLayout.LayoutParams(dp(38), dp(38)));
                    TextView frequency = label(frequencies[value] + " veces", 10, MUTED, false);
                    frequency.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams frequencyParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    frequencyParams.topMargin = dp(4);
                    cell.addView(frequency, frequencyParams);
                    row.addView(cell, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                } else {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                }
            }
            LinearLayout.LayoutParams rowParams = matchWrap();
            if (start > 0) {
                rowParams.topMargin = dp(10);
            }
            card.addView(row, rowParams);
        }
    }

    private void generate(String method) {
        List<Draw> draws = activeDraws();
        if (draws.isEmpty()) {
            message("No hay sorteos disponibles para calcular frecuencias.");
            return;
        }
        FrequencyProfile profile = buildProfile(draws);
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
            int temp = temperatureOf(value, stars, profile);
            int count = stars ? profile.starCounts[value] : profile.numberCounts[value];
            boolean matched = matchedValues.contains(value);

            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(4), dp(8), dp(4), dp(8));
            int cardBg = temp == TEMP_HOT ? HOT_BG : (temp == TEMP_COLD ? COLD_BG : PANEL);
            int cardStroke = matched ? MATCH_COLOR : (temp == TEMP_NEUTRAL ? BORDER : tempBorderColor(temp));
            cell.setBackground(rounded(cardBg, 12, cardStroke));

            TextView ballView = ball(value, stars, matched ? MATCH_COLOR : tempBorderColor(temp),
                    (matched || temp != TEMP_NEUTRAL) ? 2 : 0);
            cell.addView(ballView, new LinearLayout.LayoutParams(dp(38), dp(38)));

            String tagText = temp == TEMP_HOT ? "CALIENTE" : (temp == TEMP_COLD ? "FRÍO" : "MEDIO");
            int tagColor = temp == TEMP_HOT ? HOT_COLOR : (temp == TEMP_COLD ? COLD_COLOR : MUTED);
            TextView tag = label(tagText, 9, tagColor, true);
            tag.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tagParams = matchWrap();
            tagParams.topMargin = dp(5);
            cell.addView(tag, tagParams);

            TextView freq = label(count + "x", 10, WHITE, false);
            freq.setGravity(Gravity.CENTER);
            cell.addView(freq, matchWrap());

            LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) {
                cellParams.leftMargin = dp(6);
            }
            row.addView(cell, cellParams);
        }
        parent.addView(row, matchWrap());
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
        List<Draw> base = periodMonths == 3 ? baseDraws3m : baseDraws6m;
        List<Draw> merged = new ArrayList<>(base);
        merged.addAll(customDraws);
        Collections.sort(merged, new Comparator<Draw>() {
            @Override
            public int compare(Draw left, Draw right) {
                return right.date.compareTo(left.date);
            }
        });
        return merged;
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

    private void readCustomDraws() {
        String json = preferences.getString(CUSTOM_DRAWS, "[]");
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                customDraws.add(new Draw(item.getString("fecha"),
                        readNumberArray(item.getJSONArray("numeros")),
                        readNumberArray(item.getJSONArray("estrellas")), true));
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("No se pudieron cargar los sorteos manuales.", exception);
        }
    }

    private void persistCustomDraws() {
        JSONArray array = new JSONArray();
        for (Draw draw : customDraws) {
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
        if (!preferences.edit().putString(CUSTOM_DRAWS, array.toString()).commit()) {
            throw new IllegalStateException("No se pudieron guardar los sorteos en el dispositivo.");
        }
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
                        readNumberArray(item.getJSONArray("stars"))));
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
                array.put(item);
            } catch (JSONException exception) {
                throw new IllegalStateException("No se pudo guardar una combinación.", exception);
            }
        }
        if (!preferences.edit().putString(SAVED_COMBINATIONS, array.toString()).commit()) {
            throw new IllegalStateException("No se pudieron guardar las combinaciones en el dispositivo.");
        }
    }

    private boolean isPinEnabled() {
        return preferences.getBoolean(PIN_ENABLED, true);
    }

    private void setPinEnabled(boolean enabled) {
        if (!preferences.edit().putBoolean(PIN_ENABLED, enabled).commit()) {
            throw new IllegalStateException("No se pudo actualizar la configuración del PIN.");
        }
    }

    private boolean hasPin() {
        return preferences.contains(PIN_SALT) && preferences.contains(PIN_HASH);
    }

    private void storePin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        byte[] hash = derivePinHash(pin, salt);
        boolean stored = preferences.edit()
                .putString(PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString(PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
                .commit();
        if (!stored) {
            throw new IllegalStateException("No se pudo guardar el PIN.");
        }
    }

    private boolean verifyPin(String pin) {
        if (!hasPin()) {
            return false;
        }
        byte[] salt = Base64.decode(preferences.getString(PIN_SALT, ""), Base64.NO_WRAP);
        byte[] expected = Base64.decode(preferences.getString(PIN_HASH, ""), Base64.NO_WRAP);
        return MessageDigest.isEqual(expected, derivePinHash(pin, salt));
    }

    private byte[] derivePinHash(String pin, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, 120000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo verificar el PIN con el cifrado del dispositivo.", exception);
        } finally {
            spec.clearPassword();
        }
    }

    private boolean isValidPin(String pin) {
        return pin != null && pin.matches("[0-9]{4,8}");
    }

    private EditText pinField(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setHintTextColor(MUTED);
        field.setTextColor(WHITE);
        field.setGravity(Gravity.CENTER);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        field.setPadding(dp(14), dp(8), dp(14), dp(8));
        field.setBackground(rounded(PANEL, 12, BORDER));
        return field;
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
        layout.setPadding(dp(18), dp(8), dp(18), dp(20));
        return layout;
    }

    private LinearLayout section(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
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
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setMinHeight(dp(42));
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

        SavedCombination(String label, List<Integer> numbers, List<Integer> stars) {
            this.label = label;
            this.numbers = numbers;
            this.stars = stars;
        }
    }
}
