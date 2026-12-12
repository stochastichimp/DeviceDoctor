package app.devicedoctor.local;

import java.util.*;

class Rules {
  static final String[] statuses = {
    "PASS", "REVIEW", "FAIL", "INFO", "INCONCLUSIVE", "SKIPPED", "BLOCKED", "UNSUPPORTED"
  };

  static boolean executed(String s) {
    return Arrays.asList(statuses).indexOf(s) >= 0 && Arrays.asList(statuses).indexOf(s) < 5;
  }

  static Double watts(int mv, int ua) {
    if (mv <= 0
        || mv > 20000
        || ua == Integer.MIN_VALUE
        || ua == Integer.MAX_VALUE
        || Math.abs((long) ua) > 30000000) return null;
    return mv / 1000.0 * (ua / 1000000.0);
  }

  static double percentile(List<Double> a, double q) {
    List<Double> b = new ArrayList<>(a);
    Collections.sort(b);
    double x = q * (b.size() - 1);
    int i = (int) x;
    return b.get(i) + (b.get((int) Math.ceil(x)) - b.get(i)) * (x - i);
  }

  static class Run {
    int soc = -1, route, changes;
    Double temp;
    List<Double> samples = new ArrayList<>();

    double median() {
      return percentile(samples, .5);
    }
  }

  static String compare(Run a, Run b) {
    if (a.changes + b.changes != 0 || a.route != b.route || a.route == 0) return "UNSTABLE_ROUTE";
    if (a.soc < 20 || a.soc > 70 || b.soc < 20 || b.soc > 70 || Math.abs(a.soc - b.soc) > 5)
      return "UNMATCHED_LEVEL";
    if (a.temp != null && b.temp != null && Math.abs(a.temp - b.temp) > 3)
      return "UNMATCHED_TEMPERATURE";
    if (a.samples.size() < 30 || b.samples.size() < 30) return "INSUFFICIENT_DATA";
    double x = a.median(), y = b.median();
    if (Math.min(x, y) <= 0) return "NO_NET_CHARGE";
    if (Math.abs(x - y) / Math.max(x, y) >= .2) return x < y ? "A_LOWER" : "B_LOWER";
    return "WITHIN_20_PERCENT";
  }

  static int cell(float x, float y, int w, int h) {
    return x < 0 || y < 0 || x >= w || y >= h ? -1 : (int) (x * 8 / w) + 8 * (int) (y * 12 / h);
  }

  static int size(long free, int requested) {
    return free < 256L * 1048576 ? 0 : Math.min(32, Math.max(8, requested));
  }
}
