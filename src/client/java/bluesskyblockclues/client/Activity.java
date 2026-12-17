package bluesskyblockclues.client;

// A tracker's clock. It runs while you keep getting something and stops by itself when you go idle, so the time
// shown and the hourly rates only count the time you actually spent doing it. How long counts as idle is one
// setting for every tracker
final class Activity {
    private long last;
    private long banked;

    // Something was gained just now
    void gain() {
        long now = System.currentTimeMillis();
        if (last > 0) banked += Math.min(now - last, limit());
        last = now;
    }

    boolean started() {
        return last > 0;
    }

    boolean idle(long now) {
        return last > 0 && now - last > limit();
    }

    long active(long now) {
        return last == 0 ? 0 : banked + Math.min(now - last, limit());
    }

    // Per hour of active time; at least a minute is counted so the first gains don't look huge
    double perHour(double amount, long now) {
        return amount * 3_600_000.0 / Math.max(active(now), 60_000);
    }

    // "Time: 12:34", with the idle countdown once you've been quiet a while
    String line(long now) {
        String time = "Time: " + clock(active(now));
        if (idle(now)) return time + "  (idle, paused)";
        long quiet = now - last;
        Settings s = Settings.get();
        if (s.trackerIdle && quiet > 30_000) return time + "  idle in " + clock(limit() - quiet);
        return time;
    }

    void reset() {
        last = 0;
        banked = 0;
    }

    static boolean shown() {
        return Settings.get().trackerTime;
    }

    private static long limit() {
        Settings s = Settings.get();
        return s.trackerIdle ? Math.clamp(s.trackerIdleMinutes, 1, 15) * 60_000L : Long.MAX_VALUE / 4;
    }

    static String clock(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        long hours = seconds / 3600;
        return hours > 0 ? String.format("%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
                : String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
