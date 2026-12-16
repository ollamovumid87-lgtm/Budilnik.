package uz.budilnik;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int GREEN = Color.rgb(0, 255, 102);
    static final String[] DAYS = {"Du", "Se", "Ch", "Pa", "Ju", "Sh", "Ya"};
    LinearLayout list;
    Button musicButton;
    CheckBox task;
    CheckBox[] days = new CheckBox[7];
    String music = "";

    static JSONArray load(Context c) {
        try { return new JSONArray(c.getSharedPreferences("b", 0).getString("a", "[]")); }
        catch (JSONException e) { return new JSONArray(); }
    }

    static void save(Context c, JSONArray a) {
        c.getSharedPreferences("b", 0).edit().putString("a", a.toString()).apply();
    }

    static long next(JSONObject a) {
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, a.optInt("h"));
        t.set(Calendar.MINUTE, a.optInt("m"));
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        int mask = a.optInt("days");
        while (t.getTimeInMillis() <= System.currentTimeMillis()
                || (mask != 0 && (mask & 1 << (t.get(Calendar.DAY_OF_WEEK) + 5) % 7) == 0))
            t.add(Calendar.DATE, 1);
        return t.getTimeInMillis();
    }

    static PendingIntent pending(Context c, int code, int id, int snoozed) {
        Intent i = new Intent(c, Receiver.class).putExtra("id", id).putExtra("snoozed", snoozed);
        return PendingIntent.getBroadcast(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void set(Context c, long when, PendingIntent p) {
        AlarmManager m = c.getSystemService(AlarmManager.class);
        PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        try { m.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), p); }
        catch (SecurityException e) {
            Toast.makeText(c, "Sozlamalardan budilnik ruxsatini yoqing", Toast.LENGTH_LONG).show();
        }
    }

    static void schedule(Context c, JSONObject a) {
        int id = a.optInt("id");
        if (a.optBoolean("on")) set(c, next(a), pending(c, id, id, 0));
        else {
            AlarmManager m = c.getSystemService(AlarmManager.class);
            m.cancel(pending(c, id, id, 0));
            m.cancel(pending(c, id + 1000000, id, 0));
        }
    }

    static TextView text(Context c, String s, int size) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(GREEN);
        t.setTypeface(Typeface.MONOSPACE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, 12, 0, 12);
        return t;
    }

    static Button button(Context c, String s, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setTextColor(GREEN);
        b.setTypeface(Typeface.MONOSPACE);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    static LinearLayout column(Activity c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(32, 48, 32, 32);
        ScrollView s = new ScrollView(c);
        s.setBackgroundColor(Color.BLACK);
        s.setFitsSystemWindows(true);
        s.addView(l);
        c.setContentView(s);
        return l;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = column(this);
        root.addView(text(this, "> BUDILNIK_", 30));
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < 7; i++) {
            days[i] = new CheckBox(this);
            days[i].setText(DAYS[i]);
            days[i].setTextColor(GREEN);
            days[i].setButtonDrawable(null);
            days[i].setGravity(Gravity.CENTER);
            days[i].setPadding(0, 24, 0, 24);
            CheckBox d = days[i];
            d.setOnCheckedChangeListener((v, on) -> {
                d.setTextColor(on ? Color.BLACK : GREEN);
                d.setBackgroundColor(on ? GREEN : Color.BLACK);
            });
            row.addView(d, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(row);
        task = new CheckBox(this);
        task.setText("Uyg‘onish topshirig‘i (misol)");
        task.setTextColor(GREEN);
        root.addView(task);
        musicButton = button(this, "♪ Musiqa tanlash", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 1);
        });
        root.addView(musicButton);
        root.addView(button(this, "+ Signal qo‘shish", v ->
                new TimePickerDialog(this, (p, h, m) -> add(h, m), 7, 0, true).show()));
        list = column2(root);
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
    }

    LinearLayout column2(LinearLayout root) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        root.addView(l);
        return l;
    }

    @Override
    protected void onResume() { super.onResume(); draw(); }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        Uri u = data.getData();
        getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        music = u.toString();
        musicButton.setText("♪ Musiqa tanlandi");
    }

    void add(int h, int m) {
        int mask = 0;
        for (int i = 0; i < 7; i++) if (days[i].isChecked()) mask |= 1 << i;
        try {
            JSONObject a = new JSONObject().put("id", (int) (System.currentTimeMillis() % 1000000))
                    .put("h", h).put("m", m).put("days", mask).put("on", true)
                    .put("task", task.isChecked()).put("music", music);
            JSONArray all = load(this);
            all.put(a);
            save(this, all);
            schedule(this, a);
            draw();
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    void draw() {
        list.removeAllViews();
        JSONArray all = load(this);
        for (int i = 0; i < all.length(); i++) {
            JSONObject a = all.optJSONObject(i);
            int index = i;
            String d = "";
            for (int k = 0; k < 7; k++) if ((a.optInt("days") & 1 << k) != 0) d += DAYS[k] + " ";
            list.addView(text(this, String.format(Locale.US, "%02d:%02d", a.optInt("h"), a.optInt("m")), 36));
            list.addView(text(this, d.isEmpty() ? "bir marta" : d, 13));
            LinearLayout row = new LinearLayout(this);
            row.addView(button(this, a.optBoolean("on") ? "Yoniq" : "O‘chiq", v -> {
                try { a.put("on", !a.optBoolean("on")); all.put(index, a); }
                catch (JSONException e) { return; }
                save(this, all);
                schedule(this, a);
                draw();
            }), new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(button(this, "O‘chirish", v -> {
                try { a.put("on", false); } catch (JSONException e) { return; }
                schedule(this, a);
                all.remove(index);
                save(this, all);
                draw();
            }), new LinearLayout.LayoutParams(0, -2, 1));
            list.addView(row);
        }
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            JSONArray all = load(c);
            for (int k = 0; k < all.length(); k++) {
                JSONObject a = all.optJSONObject(k);
                if (i.getAction() != null) { schedule(c, a); continue; }
                if (a.optInt("id") != i.getIntExtra("id", -1)) continue;
                int snoozed = i.getIntExtra("snoozed", 0);
                if (snoozed == 0) {
                    if (a.optInt("days") != 0) schedule(c, a);
                    else {
                        try { a.put("on", false); } catch (JSONException e) { return; }
                        save(c, all);
                    }
                }
                c.startForegroundService(new Intent(c, Sound.class).putExtra("id", a.optInt("id"))
                        .putExtra("snoozed", snoozed).putExtra("task", a.optBoolean("task"))
                        .putExtra("music", a.optString("music")));
            }
        }
    }

    public static class Sound extends Service {
        MediaPlayer player;
        final Handler handler = new Handler(Looper.getMainLooper());
        float volume;

        @Override
        public IBinder onBind(Intent i) { return null; }

        @Override
        public int onStartCommand(Intent i, int flags, int startId) {
            if (i == null) { stopSelf(); return START_NOT_STICKY; }
            NotificationManager n = getSystemService(NotificationManager.class);
            n.createNotificationChannel(new NotificationChannel("a", "Signal", NotificationManager.IMPORTANCE_HIGH));
            PendingIntent open = PendingIntent.getActivity(this, 1,
                    new Intent(this, Ring.class).putExtras(i),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            startForeground(1, new Notification.Builder(this, "a")
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Vaqt bo‘ldi!").setContentText("To‘xtatish uchun bosing")
                    .setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
                    .setContentIntent(open).setFullScreenIntent(open, true).build());
            release();
            String music = i.getStringExtra("music");
            if (music == null || music.isEmpty() || !play(Uri.parse(music)))
                play(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            volume = 0.1f;
            louder();
            return START_NOT_STICKY;
        }

        boolean play(Uri u) {
            try {
                player = new MediaPlayer();
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM).build());
                player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
                player.setDataSource(this, u);
                player.setLooping(true);
                player.prepare();
                player.start();
                return true;
            } catch (Exception e) {
                release();
                return false;
            }
        }

        void louder() {
            if (player == null) return;
            player.setVolume(volume, volume);
            volume = Math.min(1f, volume + 0.02f);
            handler.postDelayed(this::louder, 1000);
        }

        void release() {
            handler.removeCallbacksAndMessages(null);
            if (player != null) player.release();
            player = null;
        }

        @Override
        public void onDestroy() { release(); }
    }

    public static class Ring extends Activity {
        @Override
        protected void onCreate(Bundle b) { super.onCreate(b); show(); }

        @Override
        protected void onNewIntent(Intent i) { setIntent(i); show(); }

        void show() {
            Intent i = getIntent();
            int id = i.getIntExtra("id", 0), snoozed = i.getIntExtra("snoozed", 0);
            boolean task = i.getBooleanExtra("task", false);
            Random r = new Random();
            int x = 12 + r.nextInt(18), y = 12 + r.nextInt(18);
            LinearLayout root = column(this);
            root.addView(text(this, "> UYG‘ONING_", 36));
            EditText answer = new EditText(this);
            answer.setTextColor(GREEN);
            answer.setInputType(2);
            answer.setGravity(Gravity.CENTER);
            if (task) {
                root.addView(text(this, x + " × " + y + " = ?", 30));
                root.addView(answer);
            }
            root.addView(button(this, "TO‘XTATISH", v -> {
                if (task && !answer.getText().toString().equals(String.valueOf(x * y))) {
                    answer.setText("");
                    return;
                }
                close();
            }));
            if (!task || snoozed < 3)
                root.addView(button(this, "5 daqiqadan keyin", v -> {
                    set(this, System.currentTimeMillis() + 300000, pending(this, id + 1000000, id, snoozed + 1));
                    close();
                }));
        }

        void close() {
            stopService(new Intent(this, Sound.class));
            finish();
        }

        @Override
        public void onBackPressed() { }
    }
}
