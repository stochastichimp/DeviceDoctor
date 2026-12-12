package app.devicedoctor.local;

import org.json.*;

class Summary {
  static String describe(JSONObject rec) {
    JSONArray list = rec.optJSONArray("results");
    int done = 0, total = rec.optString("plan").split(" ").length, app = total;
    StringBuilder out = new StringBuilder();
    for (String s : Rules.statuses) {
      int count = 0;
      for (int i = 0; i < list.length(); i++)
        if (list.optJSONObject(i).optString("status").equals(s)) count++;
      if (Rules.executed(s)) done += count;
      if (s.equals("UNSUPPORTED") || s.equals("BLOCKED")) app -= count;
      if (count > 0) out.append(count + " " + s + "   ");
    }
    return done
        + "/"
        + total
        + " executed   •   "
        + (app == 0 ? "No applicable coverage" : done + "/" + app + " applicable")
        + "\n"
        + out;
  }
}
