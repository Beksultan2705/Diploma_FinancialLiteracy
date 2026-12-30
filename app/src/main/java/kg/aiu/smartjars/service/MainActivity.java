package kg.aiu.smartjars.service;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "smart_jars_prefs";
    private static final String KEY_TRANSACTIONS = "transactions_json";
    private static final int MAX_JARS = 8;

    private static final String KEY_GOAL_NAME = "goal_name";
    private static final String KEY_GOAL_TARGET = "goal_target";
    private static final String KEY_GOAL_MONTHLY = "goal_monthly";

    // Верхняя панель
    private TextView tvServiceStatus;

    // Страница 1: Dashboard
    private TextView tvTotalRemaining;
    private TextView tvAiHeader, tvAiBadge, tvAiSummary;
    private TextView tvGoalTitle, tvGoalPercent, tvGoalProgressText, tvGoalDate, tvGoalPace;
    private ProgressBar pbGoalProgress;
    private JarGridAdapter jarGridAdapter;
    private final List<JarCategory> jarCategories = new ArrayList<>();

    // Страница 2: Transactions
    private TextView tvTxCount, tvMonthlyTotalSpent, tvEmptyTransactions;
    private RecyclerView rvTransactions;

    // Страница 3: Analytics (программный Canvas View)
    private SmartAnalyticsView analyticsView;

    private final List<TransactionItem> transactionList = new ArrayList<>();
    private TransactionAdapter adapter;

    // Дедупликация и защита запросов к AI
    private boolean aiRequestInFlight = false;
    private String inFlightSignature = "";
    private String latestDesiredSignature = "";
    private String lastCompletedSignature = "";
    private int lastAiHealthScore = -1;
    private String lastAiSummary = null;
    private boolean lastAiWasLocal = false;

    // Безопасная регистрация BroadcastReceiver
    private boolean isReceiverRegistered = false;

    // Вспомогательная структура для передачи прогноза цели в Dashboard и Analytics
    private static class GoalProjection {
        String goalName;
        double currentSaved;
        double baseTarget;
        double adjustedTarget;
        double effectiveMonthlySave;
        int months;
        int percent;
    }

    private final BroadcastReceiver transactionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (BankNotificationListener.ACTION_TRANSACTION_CAPTURED.equals(intent.getAction())) {
                loadSavedTransactions(true);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvServiceStatus = findViewById(R.id.tvServiceStatus);
        adapter = new TransactionAdapter(transactionList);
        adapter.setOnTransactionClickListener(this::showRecategorizeDialog);

        Button btnGrantPermission = findViewById(R.id.btnGrantPermission);
        btnGrantPermission.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        );

        Button btnClearLogs = findViewById(R.id.btnClearLogs);
        btnClearLogs.setOnClickListener(v -> {
            if (transactionList.isEmpty()) {
                Toast.makeText(this, "No transactions to clear", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Clear Transaction Logs")
                    .setMessage("Remove all " + transactionList.size() + " captured transactions?")
                    .setPositiveButton("Clear", (d, w) -> {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .edit()
                                .remove(KEY_TRANSACTIONS)
                                .apply();
                        transactionList.clear();
                        adapter.notifyDataSetChanged();
                        invalidateAiCache();
                        recalculateJars(true);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        TabLayout tabLayout = findViewById(R.id.tabLayout);
        ViewPager2 viewPager = findViewById(R.id.viewPager);
        viewPager.setOffscreenPageLimit(2);
        viewPager.setAdapter(new MainPagesAdapter());

        new TabLayoutMediator(tabLayout, viewPager, (tab, position) -> {
            if (position == 0) {
                tab.setText("Dashboard");
            } else if (position == 1) {
                tab.setText("Transactions");
            } else {
                tab.setText("Analytics");
            }
        }).attach();

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position == 2 && analyticsView != null) {
                    analyticsView.animateEntranceIfNeeded();
                }
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private class MainPagesAdapter extends RecyclerView.Adapter<MainPagesAdapter.PageViewHolder> {

        @Override
        public int getItemViewType(int position) {
            return position;
        }

        @NonNull
        @Override
        public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == 0) {
                View dashboardView = inflater.inflate(R.layout.page_dashboard, parent, false);
                bindDashboardViews(dashboardView);
                return new PageViewHolder(dashboardView);
            } else if (viewType == 1) {
                View txView = inflater.inflate(R.layout.page_transactions, parent, false);
                bindTransactionsViews(txView);
                return new PageViewHolder(txView);
            } else {
                ScrollView scrollView = new ScrollView(parent.getContext());
                scrollView.setLayoutParams(new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                ));
                scrollView.setBackgroundColor(0xFF0F172A);
                scrollView.setFillViewport(true);
                scrollView.setVerticalScrollBarEnabled(false);

                analyticsView = new SmartAnalyticsView(parent.getContext());
                scrollView.addView(analyticsView, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                ));
                return new PageViewHolder(scrollView);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
            recalculateJars(false);
        }

        @Override
        public int getItemCount() {
            return 3;
        }

        class PageViewHolder extends RecyclerView.ViewHolder {
            PageViewHolder(@NonNull View itemView) {
                super(itemView);
            }
        }
    }

    private void bindDashboardViews(View root) {
        tvTotalRemaining = root.findViewById(R.id.tvTotalRemaining);
        tvAiHeader = root.findViewById(R.id.tvAiHeader);
        tvAiBadge = root.findViewById(R.id.tvAiBadge);
        tvAiSummary = root.findViewById(R.id.tvAiSummary);

        // Нажатие на бейдж открывает список выученных привычек с TTL-таймером
        tvAiBadge.setOnClickListener(v ->
                MerchantRuleManager.showLearnedRulesDialog(this, () -> {
                    invalidateAiCache();
                    recalculateJars(true);
                })
        );

        RecyclerView rvJars = root.findViewById(R.id.rvJars);
        rvJars.setLayoutManager(new GridLayoutManager(this, 2));
        jarGridAdapter = new JarGridAdapter(jarCategories, this::showEditSingleJarDialog);
        rvJars.setAdapter(jarGridAdapter);

        root.findViewById(R.id.btnAddJar).setOnClickListener(v -> showAddJarDialog());

        tvGoalTitle = root.findViewById(R.id.tvGoalTitle);
        tvGoalPercent = root.findViewById(R.id.tvGoalPercent);
        tvGoalProgressText = root.findViewById(R.id.tvGoalProgressText);
        tvGoalDate = root.findViewById(R.id.tvGoalDate);
        tvGoalPace = root.findViewById(R.id.tvGoalPace);
        pbGoalProgress = root.findViewById(R.id.pbGoalProgress);
        root.findViewById(R.id.cardGoal).setOnClickListener(v -> showGoalSettingsDialog());
    }

    private void bindTransactionsViews(View root) {
        tvTxCount = root.findViewById(R.id.tvTxCount);
        tvMonthlyTotalSpent = root.findViewById(R.id.tvMonthlyTotalSpent);
        tvEmptyTransactions = root.findViewById(R.id.tvEmptyTransactions);
        rvTransactions = root.findViewById(R.id.rvTransactions);

        rvTransactions.setLayoutManager(new LinearLayoutManager(this));
        rvTransactions.setAdapter(adapter);
    }

    // Перенос операции в любую из 6-8 банок + мгновенное обучение (Instant Override)
    private void showRecategorizeDialog(int position, TransactionItem item) {
        List<JarCategory> jars = JarCategory.loadJars(this);
        if (jars.isEmpty()) return;

        String[] labels = new String[jars.size()];
        for (int i = 0; i < jars.size(); i++) {
            labels[i] = jars.get(i).getDisplayLabel();
        }

        String rawDesc = extractRawDescription(item);

        new AlertDialog.Builder(this)
                .setTitle("Move " + String.format(Locale.US, "%.0f KGS", item.amount) + " to Jar")
                .setItems(labels, (dialog, which) -> {
                    JarCategory chosen = jars.get(which);
                    String newLabel = chosen.getDisplayLabel();

                    SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                    try {
                        JSONArray history = new JSONArray(prefs.getString(KEY_TRANSACTIONS, "[]"));
                        int targetIdx = findTransactionJsonIndex(history, position, item, rawDesc);
                        if (targetIdx >= 0) {
                            history.getJSONObject(targetIdx).put("category", newLabel);
                            prefs.edit().putString(KEY_TRANSACTIONS, history.toString()).apply();
                        }
                    } catch (Exception ignored) {}

                    String learnedKey = MerchantRuleManager.learnRule(this, rawDesc, chosen.id, newLabel);

                    invalidateAiCache();
                    loadSavedTransactions(true);

                    if (learnedKey != null) {
                        Toast.makeText(this,
                                "Moved to " + newLabel + " • Learned «" + learnedKey + "» (60d TTL)",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Moved to " + newLabel, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private int findTransactionJsonIndex(JSONArray history, int preferredPos,
                                         TransactionItem item, String rawDesc) {
        if (preferredPos >= 0 && preferredPos < history.length()) {
            JSONObject obj = history.optJSONObject(preferredPos);
            if (obj != null && Math.abs(obj.optDouble("amount", -1.0) - item.amount) < 0.01) {
                return preferredPos;
            }
        }
        // Резервный поиск, если список обновился во время показа диалога
        for (int i = 0; i < history.length(); i++) {
            JSONObject obj = history.optJSONObject(i);
            if (obj == null) continue;
            String candidateDesc = obj.optString("text",
                    obj.optString("sanitizedText",
                            obj.optString("description",
                                    obj.optString("rawText", ""))));
            if (Math.abs(obj.optDouble("amount", -1.0) - item.amount) < 0.01
                    && candidateDesc.equals(rawDesc)) {
                return i;
            }
        }
        return (preferredPos >= 0 && preferredPos < history.length()) ? preferredPos : -1;
    }

    private void showAddJarDialog() {
        List<JarCategory> current = JarCategory.loadJars(this);
        if (current.size() >= MAX_JARS) {
            Toast.makeText(this, "Maximum " + MAX_JARS + " jars reached", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] presets = {
                "🛍️ Shopping (5 000 KGS)",
                "🚕 Transport (4 000 KGS)",
                "💊 Health & Gym (5 000 KGS)",
                "🎮 Entertainment (4 000 KGS)",
                "✏️ Custom Category..."
        };

        new AlertDialog.Builder(this)
                .setTitle("Add New Virtual Jar (" + current.size() + "/" + MAX_JARS + ")")
                .setItems(presets, (dialog, which) -> {
                    if (which == 4) {
                        showCustomJarInputDialog();
                    } else {
                        String[][] presetData = {
                                {"shopping", "🛍️", "Shopping", "5000"},
                                {"transport", "🚕", "Transport", "4000"},
                                {"health", "💊", "Health", "5000"},
                                {"leisure", "🎮", "Leisure", "4000"}
                        };
                        String[] chosen = presetData[which];
                        int[] colors = JarCategory.PALETTE[current.size() % JarCategory.PALETTE.length];
                        current.add(new JarCategory(
                                chosen[0] + "_" + System.currentTimeMillis(),
                                chosen[1],
                                chosen[2],
                                Double.parseDouble(chosen[3]),
                                colors[0],
                                colors[1]
                        ));
                        JarCategory.saveJars(this, current);
                        invalidateAiCache();
                        recalculateJars(true);
                        Toast.makeText(this, "Added " + chosen[1] + " " + chosen[2], Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCustomJarInputDialog() {
        List<JarCategory> current = JarCategory.loadJars(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etEmoji = new EditText(this);
        etEmoji.setHint("Icon Emoji (e.g., ☕, 🚕, 👕)");
        etEmoji.setText("📦");
        container.addView(etEmoji);

        EditText etName = new EditText(this);
        etName.setHint("Category Name (e.g., Transport)");
        container.addView(etName);

        EditText etLimit = createBudgetInput(container, "Monthly Limit (KGS)", 5000f);

        new AlertDialog.Builder(this)
                .setTitle("Create Custom Jar")
                .setView(container)
                .setPositiveButton("Create", (dialog, which) -> {
                    String emoji = etEmoji.getText().toString().trim();
                    if (emoji.isEmpty()) emoji = "📦";
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = "Custom";
                    float limit = Math.max(100f, parseAmount(etLimit, 5000f));

                    int[] colors = JarCategory.PALETTE[current.size() % JarCategory.PALETTE.length];
                    current.add(new JarCategory(
                            "custom_" + System.currentTimeMillis(),
                            emoji,
                            name,
                            limit,
                            colors[0],
                            colors[1]
                    ));
                    JarCategory.saveJars(this, current);
                    invalidateAiCache();
                    recalculateJars(true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditSingleJarDialog(JarCategory targetJar) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Category Name");
        etName.setText(targetJar.name);
        container.addView(etName);

        EditText etLimit = createBudgetInput(container, "Monthly Limit (KGS)", (float) targetJar.limit);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(targetJar.emoji + " Edit Jar")
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    List<JarCategory> all = JarCategory.loadJars(this);
                    for (JarCategory jar : all) {
                        if (jar.id.equals(targetJar.id)) {
                            String newName = etName.getText().toString().trim();
                            if (!newName.isEmpty()) jar.name = newName;
                            jar.limit = Math.max(100f, parseAmount(etLimit, (float) jar.limit));
                            break;
                        }
                    }
                    JarCategory.saveJars(this, all);
                    invalidateAiCache();
                    recalculateJars(true);
                })
                .setNegativeButton("Cancel", null);

        List<JarCategory> all = JarCategory.loadJars(this);
        if (all.size() > 2) {
            builder.setNeutralButton("Delete Jar", (dialog, which) -> {
                List<JarCategory> updated = new ArrayList<>();
                for (JarCategory jar : all) {
                    if (!jar.id.equals(targetJar.id)) {
                        updated.add(jar);
                    }
                }
                JarCategory.saveJars(this, updated);
                invalidateAiCache();
                recalculateJars(true);
                Toast.makeText(this, "Deleted " + targetJar.name, Toast.LENGTH_SHORT).show();
            });
        }

        builder.show();
    }

    private void showGoalSettingsDialog() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView tvNameLabel = new TextView(this);
        tvNameLabel.setText("Goal Name");
        tvNameLabel.setTextSize(13f);
        tvNameLabel.setPadding(0, 8, 0, 4);
        container.addView(tvNameLabel);

        EditText etName = new EditText(this);
        etName.setHint("e.g., Digital Piano");
        etName.setText(prefs.getString(KEY_GOAL_NAME, "Digital Piano"));
        container.addView(etName);

        EditText etTarget = createBudgetInput(container, "Target Price (KGS)",
                prefs.getFloat(KEY_GOAL_TARGET, 15000f));
        EditText etMonthly = createBudgetInput(container, "Planned Monthly Deposit (KGS)",
                prefs.getFloat(KEY_GOAL_MONTHLY, 4000f));

        new AlertDialog.Builder(this)
                .setTitle("Savings Goal")
                .setMessage(String.format(Locale.US,
                        "Set your target item and monthly savings plan. The timeline assumes prices keep rising at Kyrgyzstan's 2025 rate (%.1f%% per year, World Bank).",
                        SavingsGoalCalculator.ANNUAL_CPI_RATE * 100.0))
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = "Digital Piano";
                    float target = Math.max(100f, parseAmount(etTarget, 15000f));
                    float monthly = Math.max(100f, parseAmount(etMonthly, 4000f));

                    prefs.edit()
                            .putString(KEY_GOAL_NAME, name)
                            .putFloat(KEY_GOAL_TARGET, target)
                            .putFloat(KEY_GOAL_MONTHLY, monthly)
                            .apply();

                    recalculateJars(false);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText createBudgetInput(LinearLayout parent, String label, float currentValue) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13f);
        tv.setPadding(0, 16, 0, 4);
        parent.addView(tv);

        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setText(String.format(Locale.US, "%.0f", currentValue));
        et.setSelectAllOnFocus(true);
        parent.addView(et);
        return et;
    }

    private float parseAmount(EditText et, float fallback) {
        try {
            String val = et.getText().toString().trim();
            return val.isEmpty() ? fallback : Float.parseFloat(val);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
        loadSavedTransactions(false);

        // Предложение очистить старые локальные правила при переезде/смене валюты
        if (MerchantRuleManager.shouldSuggestRegionReset(this)) {
            MerchantRuleManager.markRegionResetPrompted(this);
            new AlertDialog.Builder(this)
                    .setTitle("🌍 New Region Detected")
                    .setMessage("Multiple foreign-currency transactions detected. Archive old local merchant rules?")
                    .setPositiveButton("Clear Old Rules", (d, w) -> {
                        MerchantRuleManager.clearAllRules(this);
                        invalidateAiCache();
                        recalculateJars(true);
                        Toast.makeText(this, "Old regional rules cleared", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Keep", null)
                    .show();
        }

        if (!isReceiverRegistered) {
            IntentFilter filter = new IntentFilter(BankNotificationListener.ACTION_TRANSACTION_CAPTURED);
            ContextCompat.registerReceiver(this, transactionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
            isReceiverRegistered = true;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(transactionReceiver);
            } catch (IllegalArgumentException ignored) {}
            isReceiverRegistered = false;
        }
    }

    @Override
    protected void onDestroy() {
        aiRequestInFlight = false;
        inFlightSignature = "";
        super.onDestroy();
    }

    private void loadSavedTransactions(boolean forceAiRefresh) {
        transactionList.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        try {
            JSONArray array = new JSONArray(prefs.getString(KEY_TRANSACTIONS, "[]"));
            for (int i = 0; i < array.length(); i++) {
                transactionList.add(TransactionItem.fromJson(array.getJSONObject(i)));
            }
        } catch (Exception ignored) {}
        adapter.notifyDataSetChanged();
        recalculateJars(forceAiRefresh);
    }

    private void invalidateAiCache() {
        lastCompletedSignature = "";
        lastAiSummary = null;
    }

    private void recalculateJars(boolean forceAiRefresh) {
        List<JarCategory> jars = JarCategory.loadJars(this);
        Map<String, Double> spentByJarId = new HashMap<>();

        double totalSpent = 0.0;
        double savingsSpent = 0.0;

        for (TransactionItem item : transactionList) {
            if (item == null) continue;
            totalSpent += item.amount;
            String cat = item.category != null ? item.category : "";
            String matchedJarId = matchTransactionToJarId(cat, jars);
            double prev = spentByJarId.containsKey(matchedJarId) ? spentByJarId.get(matchedJarId) : 0.0;
            spentByJarId.put(matchedJarId, prev + item.amount);

            if (cat.toLowerCase(Locale.ROOT).contains("saving")) {
                savingsSpent += item.amount;
            }
        }

        // Обновляем вкладку 2 (Transactions)
        if (tvTxCount != null && tvMonthlyTotalSpent != null && tvEmptyTransactions != null && rvTransactions != null) {
            int count = transactionList.size();
            tvTxCount.setText(count + (count == 1 ? " captured operation" : " captured operations"));
            tvMonthlyTotalSpent.setText(String.format(Locale.US, "- %.0f KGS", totalSpent));

            if (count == 0) {
                tvEmptyTransactions.setVisibility(View.VISIBLE);
                rvTransactions.setVisibility(View.GONE);
            } else {
                tvEmptyTransactions.setVisibility(View.GONE);
                rvTransactions.setVisibility(View.VISIBLE);
            }
        }

        // Общие расчёты бюджета и дат текущего месяца
        double totalSalary = 0.0;
        for (JarCategory jar : jars) {
            totalSalary += jar.limit;
        }
        double totalRem = Math.max(0.0, totalSalary - totalSpent);

        Calendar nowCal = Calendar.getInstance();
        int currentDay = nowCal.get(Calendar.DAY_OF_MONTH);
        int daysInMonth = nowCal.getActualMaximum(Calendar.DAY_OF_MONTH);
        int daysLeft = Math.max(1, daysInMonth - currentDay + 1);
        double safeDaily = totalRem / daysLeft;

        GoalProjection goalProj = computeGoalProjection(savingsSpent, totalRem);
        int rulesCount = MerchantRuleManager.loadActiveRules(this).size();

        // Обновляем вкладку 1 (Dashboard)
        if (jarGridAdapter != null) {
            jarGridAdapter.updateData(jars, spentByJarId);
        }
        if (tvTotalRemaining != null) {
            tvTotalRemaining.setText(String.format(Locale.US, "%.0f / %.0f KGS", totalRem, totalSalary));
        }
        updateGoalCard(goalProj);

        // Обновляем вкладку 3 (Analytics)
        if (analyticsView != null) {
            List<SmartAnalyticsView.SliceData> slices = new ArrayList<>();
            for (int i = 0; i < jars.size(); i++) {
                JarCategory jar = jars.get(i);
                double spent = spentByJarId.containsKey(jar.id) ? spentByJarId.get(jar.id) : 0.0;
                int color = SmartAnalyticsView.CHART_COLORS[i % SmartAnalyticsView.CHART_COLORS.length];
                slices.add(new SmartAnalyticsView.SliceData(jar.id, jar.emoji, jar.name, spent, jar.limit, color));
            }

            DailySeriesResult dailySeries = buildCurrentMonthCumulative(nowCal, currentDay, daysInMonth);

            analyticsView.updateData(
                    slices,
                    totalSalary,
                    totalSpent,
                    safeDaily,
                    currentDay,
                    daysInMonth,
                    dailySeries.cumulative,
                    dailySeries.hasExactData,
                    rulesCount,
                    goalProj.goalName,
                    goalProj.currentSaved,
                    goalProj.baseTarget,
                    goalProj.effectiveMonthlySave,
                    SavingsGoalCalculator.ANNUAL_CPI_RATE
            );
        }

        // Запрос к AI с дедупликацией по сигнатуре состояния
        double foodAlloc = getJarLimitByName(jars, "food", 20000);
        double billsAlloc = getJarLimitByName(jars, "bill", 10000);
        double transAlloc = getJarLimitByName(jars, "transfer", 15000);
        double savAlloc = getJarLimitByName(jars, "saving", 15000);

        requestBudgetInsights(
                totalSalary, foodAlloc, billsAlloc, transAlloc, savAlloc,
                totalSpent, safeDaily, jars.size(), daysLeft, rulesCount, forceAiRefresh
        );
    }

    private void requestBudgetInsights(
            double totalSalary,
            double foodAlloc,
            double billsAlloc,
            double transAlloc,
            double savAlloc,
            double totalSpent,
            double safeDaily,
            int jarCount,
            int daysLeft,
            int rulesCount,
            boolean forceRefresh
    ) {
        int txHash = 17;
        for (TransactionItem item : transactionList) {
            if (item == null) continue;
            txHash = 31 * txHash + (item.category != null ? item.category.hashCode() : 0);
            txHash = 31 * txHash + (int) Math.round(item.amount);
        }

        final String signature = String.format(Locale.US,
                "%.0f|%.0f|%.0f|%.0f|%.0f|%.0f|%d|%d|%d",
                totalSalary, foodAlloc, billsAlloc, transAlloc, savAlloc,
                totalSpent, transactionList.size(), rulesCount, txHash);

        latestDesiredSignature = signature;

        if (!forceRefresh) {
            if (aiRequestInFlight && signature.equals(inFlightSignature)) {
                return;
            }
            if (signature.equals(lastCompletedSignature) && lastAiSummary != null) {
                applyAiBanner(lastAiHealthScore, lastAiSummary, rulesCount, lastAiWasLocal);
                return;
            }
        } else if (aiRequestInFlight && signature.equals(inFlightSignature)) {
            // Такой же запрос уже выполняется прямо сейчас — не плодим дубль
            return;
        }

        aiRequestInFlight = true;
        inFlightSignature = signature;

        AiApiClient.fetchBudgetInsights(
                totalSalary, foodAlloc, billsAlloc, transAlloc, savAlloc,
                new ArrayList<>(transactionList),
                new AiApiClient.InsightsCallback() {
                    @Override
                    public void onSuccess(int healthScore, String summaryText) {
                        runOnUiThread(() -> {
                            if (signature.equals(inFlightSignature)) {
                                aiRequestInFlight = false;
                                inFlightSignature = "";
                            }
                            if (isFinishing() || isDestroyed()) return;
                            if (!signature.equals(latestDesiredSignature)) return;

                            lastCompletedSignature = signature;
                            lastAiHealthScore = healthScore;
                            lastAiSummary = summaryText;
                            lastAiWasLocal = false;
                            applyAiBanner(healthScore, summaryText, rulesCount, false);
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> {
                            if (signature.equals(inFlightSignature)) {
                                aiRequestInFlight = false;
                                inFlightSignature = "";
                            }
                            if (isFinishing() || isDestroyed()) return;
                            if (!signature.equals(latestDesiredSignature)) return;

                            String localSummary = String.format(Locale.US,
                                    "Safe daily budget: %.0f KGS/day across %d jars for the next %d days.",
                                    safeDaily, jarCount, daysLeft);

                            lastCompletedSignature = signature;
                            lastAiHealthScore = -1;
                            lastAiSummary = localSummary;
                            lastAiWasLocal = true;
                            applyAiBanner(-1, localSummary, rulesCount, true);
                        });
                    }
                }
        );
    }

    private void applyAiBanner(int healthScore, String summaryText, int rulesCount, boolean isLocal) {
        if (tvAiHeader == null || tvAiSummary == null || tvAiBadge == null) return;
        tvAiHeader.setText("🤖 AI Financial Coach");
        if (isLocal) {
            tvAiBadge.setText("Local AI • " + rulesCount + " rules");
        } else {
            tvAiBadge.setText("Score: " + healthScore + " • " + rulesCount + " rules");
        }
        tvAiSummary.setText(summaryText);
    }

    private static class DailySeriesResult {
        final double[] cumulative;
        final boolean hasExactData;

        DailySeriesResult(double[] cumulative, boolean hasExactData) {
            this.cumulative = cumulative;
            this.hasExactData = hasExactData;
        }
    }

    private DailySeriesResult buildCurrentMonthCumulative(Calendar nowCal, int currentDay, int daysInMonth) {
        double[] daily = new double[daysInMonth + 1];
        int targetYear = nowCal.get(Calendar.YEAR);
        int targetMonth = nowCal.get(Calendar.MONTH);
        int matched = 0;

        Calendar txCal = Calendar.getInstance();
        for (TransactionItem item : transactionList) {
            if (item == null) continue;
            long ts = extractTimestampMillis(item);
            if (ts <= 0) continue;

            txCal.setTimeInMillis(ts);
            if (txCal.get(Calendar.YEAR) == targetYear && txCal.get(Calendar.MONTH) == targetMonth) {
                int day = Math.min(currentDay, Math.max(1, txCal.get(Calendar.DAY_OF_MONTH)));
                daily[day] += item.amount;
                matched++;
            }
        }

        if (matched == 0 || matched < transactionList.size()) {
            // Если не у всех операций есть дата текущего месяца — отдаём честный линейный темп
            return new DailySeriesResult(new double[0], false);
        }

        double[] cum = new double[daysInMonth + 1];
        double running = 0.0;
        for (int d = 1; d <= currentDay; d++) {
            running += daily[d];
            cum[d] = running;
        }
        return new DailySeriesResult(cum, true);
    }

    private long extractTimestampMillis(TransactionItem item) {
        try {
            JSONObject obj = item.toJson();
            String[] numericKeys = {"timestamp", "timeMillis", "time", "createdAt", "dateMillis"};
            for (String key : numericKeys) {
                if (obj.has(key)) {
                    long val = obj.optLong(key, 0L);
                    if (val > 0L) {
                        return val < 100_000_000_000L ? val * 1000L : val;
                    }
                }
            }

            String[] dateKeys = {"date", "timestampStr", "timeStr"};
            String[] patterns = {
                    "yyyy-MM-dd'T'HH:mm:ss",
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd",
                    "dd.MM.yyyy HH:mm",
                    "dd.MM.yyyy",
                    "dd/MM/yyyy"
            };
            for (String key : dateKeys) {
                String raw = obj.optString(key, "").trim();
                if (raw.isEmpty()) continue;
                for (String p : patterns) {
                    try {
                        Date parsed = new SimpleDateFormat(p, Locale.US).parse(raw);
                        if (parsed != null) return parsed.getTime();
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception ignored) {}
        return 0L;
    }

    private String extractRawDescription(TransactionItem item) {
        if (item == null) return "";
        try {
            JSONObject json = item.toJson();
            if (json == null) return "";
            return json.optString("text",
                    json.optString("sanitizedText",
                            json.optString("description",
                                    json.optString("rawText", ""))));
        } catch (Exception e) {
            return "";
        }
    }

    private String matchTransactionToJarId(String txCategory, List<JarCategory> jars) {
        if (jars.isEmpty()) return "";
        String safeTx = txCategory != null ? txCategory : "";
        String lowerTx = safeTx.toLowerCase(Locale.ROOT);
        for (JarCategory jar : jars) {
            if (jar == null) continue;
            String jarName = jar.name != null ? jar.name.trim() : "";
            if ((!jarName.isEmpty() && lowerTx.contains(jarName.toLowerCase(Locale.ROOT)))
                    || safeTx.equals(jar.getDisplayLabel())) {
                return jar.id;
            }
        }
        for (JarCategory jar : jars) {
            if (jar != null && "transfers".equals(jar.id)) return jar.id;
        }
        return jars.get(0).id;
    }

    private double getJarLimitByName(List<JarCategory> jars, String keyword, double fallback) {
        for (JarCategory jar : jars) {
            if (jar != null && jar.name != null
                    && jar.name.toLowerCase(Locale.ROOT).contains(keyword)) {
                return jar.limit;
            }
        }
        return fallback;
    }

    private GoalProjection computeGoalProjection(double currentSaved, double freeMonthlyCashflow) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        GoalProjection p = new GoalProjection();
        p.goalName = prefs.getString(KEY_GOAL_NAME, "Digital Piano");
        p.baseTarget = Math.max(100.0, prefs.getFloat(KEY_GOAL_TARGET, 15000f));
        double plannedMonthly = Math.max(100.0, prefs.getFloat(KEY_GOAL_MONTHLY, 4000f));
        p.currentSaved = Math.max(0.0, currentSaved);

        p.effectiveMonthlySave = Math.max(500.0, Math.min(plannedMonthly,
                freeMonthlyCashflow > 0
                        ? (plannedMonthly * 0.7 + freeMonthlyCashflow * 0.3)
                        : plannedMonthly * 0.8));

        SavingsGoalCalculator.Projection projection = SavingsGoalCalculator.project(
                p.currentSaved, p.baseTarget, p.effectiveMonthlySave, SavingsGoalCalculator.ANNUAL_CPI_RATE);
        double adjustedTarget = projection.finalTarget();

        p.adjustedTarget = adjustedTarget;
        p.months = projection.months;
        p.percent = (int) Math.min(100, Math.round((p.currentSaved / Math.max(1.0, adjustedTarget)) * 100.0));
        return p;
    }

    private void updateGoalCard(GoalProjection p) {
        if (tvGoalTitle == null) return;

        pbGoalProgress.setProgress(p.percent);
        tvGoalTitle.setText("🎯 " + p.goalName);
        tvGoalPercent.setText(p.percent + "%");
        tvGoalProgressText.setText(String.format(Locale.US, "%.0f / %.0f KGS (incl. CPI)",
                p.currentSaved, p.adjustedTarget));

        if (p.currentSaved >= p.adjustedTarget) {
            tvGoalDate.setText("Completed 🎉");
            tvGoalPace.setText("Target reached");
        } else {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.MONTH, p.months);
            String targetDate = new SimpleDateFormat("MMM yyyy", Locale.US).format(cal.getTime());

            tvGoalDate.setText(String.format(Locale.US, "%s (~%d mo)", targetDate, p.months));
            tvGoalPace.setText(String.format(Locale.US, "%.0f KGS / mo", p.effectiveMonthlySave));
        }
    }

    private void updateStatus() {
        boolean enabled = isNotificationServiceEnabled();
        tvServiceStatus.setText(enabled
                ? "● Listener Status: ACTIVE"
                : "● Listener Status: DISABLED");
        tvServiceStatus.setTextColor(enabled ? 0xFF4ADE80 : 0xFFF87171);
    }

    private boolean isNotificationServiceEnabled() {
        String pkgName = getPackageName();
        final String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (!TextUtils.isEmpty(flat)) {
            for (String name : flat.split(":")) {
                final ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null && TextUtils.equals(pkgName, cn.getPackageName())) {
                    return true;
                }
            }
        }
        return false;
    }
}