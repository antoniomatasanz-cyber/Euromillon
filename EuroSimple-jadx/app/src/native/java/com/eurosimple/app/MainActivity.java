package com.eurosimple.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class MainActivity extends Activity {
    private static final String PREFS = "euromillon_local";
    private static final String PIN_SALT = "pin_salt";
    private static final String PIN_HASH = "pin_hash";
    private static final String SAVED_COMBINATIONS = "saved_combinations";
    private static final int NAVY = Color.rgb(9, 20, 42);
    private static final int PANEL = Color.rgb(19, 36, 66);
    private static final int BLUE = Color.rgb(43, 111, 209);
    private static final int GOLD = Color.rgb(255, 193, 7);
    private static final int WHITE = Color.rgb(244, 247, 252);
    private static final int MUTED = Color.rgb(169, 184, 207);
    private static final int PAGE_GENERATE = 0;
    private static final int PAGE_HISTORY = 1;
    private static final int PAGE_STATS = 2;
    private static final int PAGE_SAVED = 3;

    private SharedPreferences preferences;
    private List<Draw> draws3m;
    private List<Draw> draws6m;
    private final List<SavedCombination> saved = new ArrayList<>();
    private FrameLayout content;
    private LinearLayout navigation;
    private int page = PAGE_GENERATE;
    private int periodMonths = 6;
    private Combination generated;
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
        draws3m = readDraws("historico_3m.json");
        draws6m = readDraws("historico_6m.json");
        readSavedCombinations();
        showPresentation();
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                showPinScreen(!hasPin());
            }
        }, 850);
    }

    @Override
    protected void onStop() {
        if (authenticated && !showingPin) {
            requireUnlockOnResume = true;
        }
        super.onStop();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (requireUnlockOnResume && authenticated) {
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
        TextView subtitle = label("Sorteos, estadísticas y tus combinaciones", 14, MUTED, false);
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
        TextView enter = actionButton(setup ? "Guardar PIN" : "Entrar", true, null);
        LinearLayout.LayoutParams enterParams = matchWrap();
        enterParams.topMargin = dp(20);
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
        setContentView(layout);
    }

    private void showChangePinScreen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(28), dp(24), dp(28), dp(24));
        layout.setBackgroundColor(NAVY);
        TextView title = label("Cambiar PIN", 27, WHITE, true);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, matchWrap());
        TextView hint = label("El PIN actual se reemplazará tras confirmar el nuevo.", 14, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(10);
        hintParams.bottomMargin = dp(20);
        layout.addView(hint, hintParams);
        final EditText current = pinField("PIN actual");
        final EditText next = pinField("Nuevo PIN (4–8 cifras)");
        final EditText repeat = pinField("Repite el nuevo PIN");
        layout.addView(current, matchWrap());
        addGap(layout, 10);
        layout.addView(next, matchWrap());
        addGap(layout, 10);
        layout.addView(repeat, matchWrap());
        TextView save = actionButton("Actualizar PIN", true, null);
        LinearLayout.LayoutParams saveParams = matchWrap();
        saveParams.topMargin = dp(20);
        layout.addView(save, saveParams);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String newPin = next.getText().toString();
                if (!verifyPin(current.getText().toString())) {
                    current.setError("PIN actual incorrecto");
                } else if (!isValidPin(newPin)) {
                    next.setError("Usa entre 4 y 8 cifras");
                } else if (!newPin.equals(repeat.getText().toString())) {
                    repeat.setError("Los PIN no coinciden");
                } else {
                    storePin(newPin);
                    renderMain();
                    message("PIN actualizado");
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
        setContentView(layout);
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
        TextView title = label("EuroMillón", 20, WHITE, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        titleParams.leftMargin = dp(10);
        header.addView(title, titleParams);
        TextView pinButton = actionButton("PIN", false, null);
        header.addView(pinButton, new LinearLayout.LayoutParams(dp(62), dp(40)));
        pinButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showChangePinScreen();
            }
        });
        screen.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));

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
        pageLayout.addView(label("Elige el periodo y el criterio de selección.", 14, MUTED, false));
        addGap(pageLayout, 16);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 18);
        addSectionTitle(pageLayout, "Criterio de generación");
        addAction(pageLayout, "Más frecuentes", "Usa los números que más han salido.", new Runnable() {
            @Override public void run() { generate("Más frecuentes"); }
        });
        addAction(pageLayout, "Menos frecuentes", "Usa los números que menos han salido.", new Runnable() {
            @Override public void run() { generate("Menos frecuentes"); }
        });
        addAction(pageLayout, "Mixta 80/20", "Combina números frecuentes y poco frecuentes.", new Runnable() {
            @Override public void run() { generate("Mixta 80/20"); }
        });
        addAction(pageLayout, "Aleatoria", "Elige números sin repetir al azar.", new Runnable() {
            @Override public void run() { generate("Aleatoria"); }
        });
        if (generated != null) {
            addGap(pageLayout, 18);
            LinearLayout card = section(pageLayout);
            card.addView(label("Tu combinación · " + generatedLabel, 17, WHITE, true));
            addGap(card, 14);
            addBalls(card, generated.numbers, false);
            addGap(card, 8);
            addBalls(card, generated.stars, true);
            addGap(card, 12);
            TextView save = actionButton("Guardar combinación", true, null);
            card.addView(save, matchWrap());
            save.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    saved.add(new SavedCombination(generatedLabel,
                            new ArrayList<>(generated.numbers), new ArrayList<>(generated.stars)));
                    persistSavedCombinations();
                    message("Combinación guardada");
                    renderPage();
                }
            });
        }
        addGap(pageLayout, 12);
        pageLayout.addView(label("Las frecuencias describen sorteos pasados y no predicen los próximos resultados.", 12, MUTED, false));
        return pageLayout;
    }

    private LinearLayout buildHistoryPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Historial de sorteos", 23, WHITE, true));
        pageLayout.addView(label("Resultados incluidos en los datos de la app.", 14, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        addGap(pageLayout, 8);
        List<Draw> draws = activeDraws();
        pageLayout.addView(label(draws.size() + " sorteos · últimos " + periodMonths + " meses", 13, MUTED, false));
        for (Draw draw : draws) {
            LinearLayout card = section(pageLayout);
            card.addView(label(draw.date, 15, WHITE, true));
            addGap(card, 10);
            addBalls(card, draw.numbers, false);
            addGap(card, 6);
            addBalls(card, draw.stars, true);
        }
        return pageLayout;
    }

    private LinearLayout buildStatsPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Números más fríos y calientes", 22, WHITE, true));
        pageLayout.addView(label("Frecuencia de aparición en el periodo elegido.", 14, MUTED, false));
        addGap(pageLayout, 14);
        addPeriodPicker(pageLayout);
        Counts counts = count(activeDraws());
        addFrequencySection(pageLayout, "Números más calientes", counts.numbers, true, 10, false);
        addFrequencySection(pageLayout, "Números más fríos", counts.numbers, false, 10, false);
        addFrequencySection(pageLayout, "Estrellas más calientes", counts.stars, true, 5, true);
        addFrequencySection(pageLayout, "Estrellas más frías", counts.stars, false, 5, true);
        addGap(pageLayout, 12);
        pageLayout.addView(label("Los sorteos son aleatorios: una frecuencia pasada no cambia la probabilidad futura.", 12, MUTED, false));
        return pageLayout;
    }

    private LinearLayout buildSavedPage() {
        LinearLayout pageLayout = pageLayout();
        pageLayout.addView(label("Combinaciones guardadas", 23, WHITE, true));
        pageLayout.addView(label("Se conservan en este dispositivo.", 14, MUTED, false));
        addGap(pageLayout, 12);
        if (saved.isEmpty()) {
            LinearLayout empty = section(pageLayout);
            empty.addView(label("Todavía no tienes combinaciones guardadas. Genera una y pulsa «Guardar combinación».", 15, MUTED, false));
            return pageLayout;
        }
        for (int i = 0; i < saved.size(); i++) {
            final int index = i;
            SavedCombination item = saved.get(i);
            LinearLayout card = section(pageLayout);
            card.addView(label(item.label, 16, WHITE, true));
            addGap(card, 10);
            addBalls(card, item.numbers, false);
            addGap(card, 6);
            addBalls(card, item.stars, true);
            addGap(card, 10);
            TextView delete = actionButton("Eliminar", false, null);
            card.addView(delete, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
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
                                     final boolean hottest, int limit, boolean stars) {
        addGap(parent, 12);
        LinearLayout card = section(parent);
        card.addView(label(title, 17, WHITE, true));
        addGap(card, 10);
        List<Integer> values = new ArrayList<>();
        int last = stars ? 12 : 50;
        for (int i = 1; i <= last; i++) {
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
        int count = Math.min(limit, values.size());
        for (int start = 0; start < count; start += 5) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = start; i < Math.min(start + 5, count); i++) {
                int value = values.get(i);
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                TextView ball = ball(value, stars);
                cell.addView(ball, new LinearLayout.LayoutParams(dp(36), dp(36)));
                TextView frequency = label(frequencies[value] + " veces", 10, MUTED, false);
                frequency.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams frequencyParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                frequencyParams.topMargin = dp(4);
                cell.addView(frequency, frequencyParams);
                row.addView(cell, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1));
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
        Counts counts = count(draws);
        List<Integer> numbers;
        List<Integer> stars;
        if ("Aleatoria".equals(method)) {
            numbers = randomValues(50, 5);
            stars = randomValues(12, 2);
        } else if ("Mixta 80/20".equals(method)) {
            numbers = mixedValues(counts.numbers, 50, 5, 1);
            stars = mixedValues(counts.stars, 12, 2, 1);
        } else {
            boolean hot = "Más frecuentes".equals(method);
            numbers = rankedValues(counts.numbers, 50, 5, hot);
            stars = rankedValues(counts.stars, 12, 2, hot);
        }
        generated = new Combination(numbers, stars);
        generatedLabel = method + " · " + periodMonths + " meses";
        renderPage();
    }

    private List<Integer> mixedValues(int[] frequencies, int range, int amount, int coldCount) {
        List<Integer> hot = rankedValues(frequencies, range, range, true);
        List<Integer> cold = rankedValues(frequencies, range, range, false);
        Collections.shuffle(hot);
        Collections.shuffle(cold);
        List<Integer> chosen = new ArrayList<>();
        for (int i = 0; i < coldCount && i < cold.size(); i++) {
            chosen.add(cold.get(i));
        }
        for (Integer value : hot) {
            if (chosen.size() >= amount) {
                break;
            }
            if (!chosen.contains(value)) {
                chosen.add(value);
            }
        }
        Collections.sort(chosen);
        return chosen;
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
        List<Integer> chosen = new ArrayList<>(values.subList(0, Math.min(amount, values.size())));
        Collections.sort(chosen);
        return chosen;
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
        return periodMonths == 3 ? draws3m : draws6m;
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

    private List<Draw> readDraws(String assetName) {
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
                        readNumberArray(item.getJSONArray("estrellas"))));
            }
            return draws;
        } catch (IOException | JSONException exception) {
            throw new IllegalStateException("No se pudo leer el historial " + assetName, exception);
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
        field.setBackground(rounded(PANEL, 12, 0));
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
        card.setBackground(rounded(PANEL, 16, 0));
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(10);
        parent.addView(card, params);
        return card;
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        parent.addView(label(title, 17, WHITE, true));
    }

    private void addBalls(LinearLayout parent, List<Integer> values, boolean stars) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (Integer value : values) {
            row.addView(ball(value, stars), new LinearLayout.LayoutParams(dp(36), dp(36)));
            row.addView(new View(this), new LinearLayout.LayoutParams(dp(6), 1));
        }
        parent.addView(row, matchWrap());
    }

    private TextView ball(int value, boolean star) {
        TextView view = label(String.format(java.util.Locale.ROOT, "%02d", value), 13,
                star ? NAVY : WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(star ? GOLD : BLUE, 100, 0));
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
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            drawable.setStroke(dp(1), strokeColor);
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

        Draw(String date, List<Integer> numbers, List<Integer> stars) {
            this.date = date;
            this.numbers = numbers;
            this.stars = stars;
        }
    }

    private static final class Counts {
        final int[] numbers = new int[51];
        final int[] stars = new int[13];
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
