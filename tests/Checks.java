package app.devicedoctor.local;

import java.util.*;
import org.json.*;

class Checks {
  static int count;

  static void check(boolean ok) {
    count++;
    if (!ok) throw new AssertionError("Check " + count);
  }

  static Rules.Run run(double w) {
    Rules.Run r = new Rules.Run();
    r.soc = 40;
    r.temp = 25.;
    r.route = 1;
    for (int i = 0; i < 30; i++) r.samples.add(w);
    return r;
  }

  public static void main(String[] args) {
    check(Rules.watts(4000, 3000000) == 12);
    check(Rules.watts(4100, -1000000) == -4.1);
    check(Rules.watts(4000, 0) == 0);
    check(Rules.watts(0, 1) == null);
    check(Rules.watts(-1, 1000) == null);
    check(Rules.watts(4500, Integer.MIN_VALUE) == null);
    check(Rules.watts(4500, Integer.MAX_VALUE) == null);
    check(Rules.percentile(Arrays.asList(6., 5., 0., 7.), .5) == 5.5);
    check(Rules.percentile(Arrays.asList(0., 10.), .9) == 9.);
    Rules.Run a = run(8), b = run(10);
    check(Rules.compare(a, b).equals("A_LOWER"));
    check(Rules.compare(b, a).equals("B_LOWER"));
    check(Rules.compare(run(8.1), b).equals("WITHIN_20_PERCENT"));
    b.soc = 46;
    check(Rules.compare(a, b).equals("UNMATCHED_LEVEL"));
    b.soc = 45;
    b.temp = 28.;
    check(Rules.compare(a, b).equals("A_LOWER"));
    b.temp = 28.1;
    check(Rules.compare(a, b).equals("UNMATCHED_TEMPERATURE"));
    b.temp = null;
    b.changes = 1;
    check(Rules.compare(a, b).equals("UNSTABLE_ROUTE"));
    b.changes = 0;
    b.route = 2;
    check(Rules.compare(a, b).equals("UNSTABLE_ROUTE"));
    b.route = 1;
    b.samples.remove(0);
    check(Rules.compare(a, b).equals("INSUFFICIENT_DATA"));
    b.samples.clear();
    check(Rules.compare(a, b).equals("INSUFFICIENT_DATA"));
    check(Rules.compare(run(-1), a).equals("NO_NET_CHARGE"));
    for (int i = 0; i < 96; i++)
      check(Rules.cell((i % 8) * 10 + 5, (i / 8) * 10 + 5, 80, 120) == i);
    check(Rules.cell(80, 0, 80, 120) == -1);
    check(Rules.cell(1, -1, 80, 120) == -1);
    check(Rules.size(256L * 1048576 - 1, 32) == 0);
    check(Rules.size(256L * 1048576, 100) == 32);
    check(Rules.size(256L * 1048576, 8) == 8);
    Set<String> keys = new HashSet<>();
    for (String group : Catalog.catalog)
      for (String x : group.split("[|]")) {
        check(Catalog.key(x).matches("[A-Z]{2,3}-[0-9]{2}"));
        check(keys.add(Catalog.key(x)));
        check(!Catalog.name(x).trim().isEmpty());
      }
    for (String plan : new String[] {Catalog.quick, Catalog.full}) {
      Set<String> used = new HashSet<>();
      for (String k : plan.split(" ")) {
        check(keys.contains(k));
        check(used.add(k));
      }
    }
    JSONObject rec = new JSONObject();
    JSONArray list = new JSONArray();
    rec.put("plan", "a b c d e f g h");
    rec.put("results", list);
    for (String state : Rules.statuses) list.put(new JSONObject().put("status", state));
    String report = Summary.describe(rec);
    check(report.startsWith("5/8 executed   •   5/6 applicable"));
    for (String state : Rules.statuses) check(report.contains("1 " + state));
    rec.put("plan", "a b");
    rec.put("results", new JSONArray().put(list.get(6)).put(list.get(7)));
    check(Summary.describe(rec).contains("No applicable coverage"));
    System.out.println(count + " checks passed; " + keys.size() + " catalog entries.");
  }
}
